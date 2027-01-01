# ADR 0016: índices de las tablas de `cards` y `transactions`

- **Estado:** aceptado
- **Fecha:** 27 de diciembre de 2026
- **Decide:** el dueño, como Tech Lead

## Contexto

Las migraciones V5 a V10 crean las tablas de cuentas, tarjetas, cortes, movimientos y su historial. La especificación pide justificar cada índice relevante con su `EXPLAIN ANALYZE`, como hizo el [ADR 0012](0012-indices-de-auth.md) con el login. Los periodos se calculan ([ADR 0014](0014-periodos-calculados.md)), así que las sumas leen movimientos por usuario, cuenta y fecha.

## Decisión

**Se conservan los índices actuales, sin agregar ni quitar ninguno.** La Fase 5 agregó uno, [descrito abajo](#con-categorías-por-comercio-fase-5).

Medido en PostgreSQL 18 local, con la imagen del proyecto, sin consultas en paralelo y con los datos ya en memoria. Los datos son inventados: 2,000 usuarios, 4,000 cuentas, 12,000 tarjetas, 96,000 cortes confirmados, 666,354 movimientos y 199,060 cambios. Las lecturas son de una persona con unos 6,600 movimientos, más de cuatro años a cuatro por día. "Sin índice" es la misma consulta después de quitarlo, con los demás en su lugar.

| Índice | Consulta | Sin índice | Con índice |
|---|---|---|---|
| `transactions (user_id, account_id, date)` | Movimientos de 6 días de una cuenta | 6.9 ms | 0.1 ms |
| El mismo | Un corte completo, con los movidos a mano | 7.0 ms | 3.7 ms |
| `transactions (purchase_id)`, parcial | Devoluciones de una compra | 8.3 ms | 0.04 ms |
| El mismo | Borrar los 328 movimientos de un usuario | 107 ms | 14 ms |
| `transaction_changes (user_id, changed_at)` | Ediciones del día de un usuario | 17.1 ms | 0.2 ms |

Las restricciones únicas también sirven como índices:

| Restricción | Consulta | Sin ella | Con ella |
|---|---|---|---|
| `transactions (user_id, request_id)` | Reconocer un reintento | 7.0 ms | 0.03 ms |
| `transaction_changes (transaction_id, version, field)` | Historial de un movimiento | 1.7 ms | 0.03 ms |
| La misma | Borrar los 328 movimientos de un usuario | 46 ms | 14 ms |
| `credit_accounts (user_id, request_id)` | Cuentas de un usuario | 0.3 ms | 0.06 ms |
| `cards (account_id, ending)` | Tarjetas de un usuario | 0.8 ms | 0.05 ms |
| `cutoff_rules (account_id, from_period)` | Reglas de corte de un usuario | 0.6 ms | 0.04 ms |
| `statement_cutoffs (account_id, period)` | Cortes confirmados de un usuario | 5.8 ms | 0.09 ms |

El caso más claro, borrar los movimientos de un usuario. PostgreSQL busca las devoluciones de cada fila borrada:

```text
Sin índice
 Trigger for constraint transactions_purchase_of_user: time=97.087 calls=328
 Execution Time: 107.036 ms
Con índice
 Trigger for constraint transactions_purchase_of_user: time=7.147 calls=328
 Execution Time: 13.844 ms
```

**Un corte completo no aprovecha la fecha.** Su condición es "movido a este periodo, o sin mover y entre estas fechas". Con ese `OR`, PostgreSQL usa el índice solo hasta la cuenta y descarta el resto al leer:

```text
 Bitmap Index Scan on transactions_user_id_account_id_date_idx (actual rows=3294.00 loops=1)
   Index Cond: ((user_id = ...) AND (account_id = ...))
 Rows Removed by Filter: 3206
 Execution Time: 3.659 ms
```

Se acepta: crece con los movimientos de una cuenta, no con los de todos.

**Otras consultas leen todos los movimientos de una persona o de una cuenta**, y ningún índice lo evita. Se midieron aparte, con la computadora más ocupada:

| Consulta | Tiempo |
|---|---|
| Gasto por tarjeta y categoría de dos cortes, para Inicio | 14 ms |
| Gasto actual y última tarjeta de todas las cuentas | 11 ms |
| Compras del día de un usuario | 11 ms |
| Cuentas y tarjetas con movimientos | 10 ms, y 18 ms sin el índice por cuenta y fecha |
| Total de movimientos de un demo, que son 200 como máximo | 1 ms, medido con 6,600 |

**Las llaves foráneas ya están cubiertas.** Cada una empieza con la columna de uno de los índices de arriba. `account_id` y `card_id` de `transactions` no son llaves foráneas, porque sus tablas son de otro módulo.

## Con meses sin intereses (Fase 4)

Las compras a meses se leen todas en cada pantalla, porque una de hace dos años puede tener una mensualidad en este corte. Medido el 27 de diciembre de 2026 con 666,566 movimientos inventados de 2,000 usuarios, en una persona con 3,448 por cuenta:

| Consulta | 158 compras a meses | 3,008 compras a meses |
|---|---|---|
| Compras a meses de una cuenta, con sus devoluciones | 2.9 ms | 3.2 ms |
| Total de un corte | 1.1 ms | 1.0 ms |
| Gasto por tarjeta y categoría de dos cortes | 2.5 ms | 1.4 ms |

La primera es nueva y lee todos los movimientos de la cuenta con el índice actual. **Tampoco necesita otro.** Un índice parcial de las compras a meses no cambia nada por sí solo (3.3 ms), por el `OR` con las devoluciones. Partirla en dos la bajaría a 0.7 ms, pero solo con pocas compras a meses: con miles tarda lo mismo. No vale una migración ni otro índice que escribir.

**Lo que más tarda no es la base.** Con los límites de Render, 0.1 CPU, la respuesta completa crece porque el servidor convierte y calcula cada compra a meses:

| Compras a meses en la cuenta | Cuentas | Resumen | Movimientos | Tamaño de Movimientos |
|---|---|---|---|---|
| 1, como en el demo | 0.4 s | 0.5 s | 0.5 s | 3 KB |
| 301 | 0.7 s | 0.8 s | 0.9 s | 110 KB |
| 2,001 | 1.4 s | 1.5 s | 1.8 s | 714 KB |

Al abrir la app, Inicio pide las cuentas y después el resumen, así que esos dos tiempos se suman. Se acepta: ni 300 compras a meses en una sola cuenta son un uso normal.

## Con categorías por comercio (Fase 5)

Cada compra que llega sola busca la última categoría que la persona eligió para ese comercio. **Se agrega un índice parcial**, `transactions (user_id, merchant_key, category_chosen_at DESC)`, solo con las compras donde alguien eligió.

Medido el 1 de enero de 2027 en PostgreSQL 18 local, con 666,270 movimientos inventados de 2,000 usuarios, en una persona con 6,600 compras en 300 comercios y una elección en una de cada tres:

| Consulta | Sin índice | Con índice |
|---|---|---|
| Última categoría elegida para un comercio | 7.8 ms | 0.04 ms |
| Un comercio nuevo | 9.7 ms | 0.03 ms |
| Escribir 330 compras con elección | 15.8 ms | 15.6 ms |

```text
Sin índice
 Bitmap Heap Scan on transactions (actual time=1.930..7.674 rows=22.00 loops=1)
   Rows Removed by Filter: 6578
 Execution Time: 7.807 ms
Con índice
 Index Scan using transactions_chosen_category_idx (actual time=0.019..0.019 rows=1.00 loops=1)
   Index Cond: ((user_id = $1) AND (merchant_key = $2))
 Execution Time: 0.034 ms
```

Ocupa 17 MB para esos movimientos, que miden 114 MB. PostgreSQL solo usa un índice parcial si la consulta repite su condición, y aquí la repite tal cual. Una compra que heredó su categoría no entra en él.

## Alternativas

- **Partir la consulta de un corte en dos, unidas con `UNION ALL`,** con otro índice para los movidos a mano. Usaría la fecha, pero complica las consultas que comparten esa condición para ganar unos milisegundos.
- **Un índice por `created_at`** para contar las compras del día. Sería otro índice que escribir en cada compra, para una cuenta que se hace una vez al guardar.
- **Quitar `transactions (id, user_id)` y `credit_accounts (id, user_id)`,** que repiten la llave primaria. No se puede: las llaves foráneas compuestas la necesitan, y son las que impiden mezclar datos de dos usuarios.

## Consecuencias

- Cada movimiento escribe en cuatro índices, y en cinco si es una devolución ligada o una compra con categoría elegida. Con los máximos diarios y el límite de peticiones por sesión, no pesa.
- Los tiempos son de una computadora local, no de Neon. Importa la proporción, no la cifra.

## Cuándo revisarla

Si una cuenta pasa de unas 300 compras a meses, porque Inicio ya tardaría 1.5 s al abrir la app, de unos 10,000 movimientos, o aparece una consulta que ningún índice cubre.
