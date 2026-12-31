# Registros de decisiones de arquitectura (ADR)

Cada ADR explica una decisión que cuesta revertir: el contexto, lo que se decidió, las alternativas y sus consecuencias. Para proponer un cambio grande antes de decidirlo, usa un [RFC](../rfc/0000-template.md).

| ADR | Decisión | Estado |
|---|---|---|
| [0001](0001-monolito-modular.md) | Monolito modular con Spring Modulith | Aceptado |
| [0002](0002-arquitectura-hexagonal.md) | Arquitectura hexagonal dentro de cada módulo | Aceptado |
| [0003](0003-lo-que-se-dejo-fuera.md) | Sin microservicios, Kubernetes, Redis ni NATS | Aceptado |
| [0004](0004-emision-propia-de-tokens.md) | Emisión propia de tokens con Spring Security | Aceptado |
| [0005](0005-llaves-es256-y-rotacion.md) | Llaves ES256 en un JWK Set y su rotación | Aceptado |
| [0006](0006-reautenticacion.md) | Reautenticación con una sesión efímera de iOS | Aceptado |
| [0007](0007-limites-en-memoria.md) | Límites de intentos en memoria | Aceptado |
| [0008](0008-revocacion-en-memoria.md) | Revocación inmediata con una lista en memoria | Aceptado |
| [0009](0009-purga-sin-sondeo.md) | Purga de datos vencidos sin sondeo | Aceptado |
| [0010](0010-navegacion-con-expo-router.md) | Navegación con Expo Router | Aceptado |
| [0011](0011-borrado-de-cuenta-entre-modulos.md) | Borrado de cuenta entre módulos con un evento | Aceptado |
| [0012](0012-indices-de-auth.md) | Índices de las tablas de `auth` | Aceptado |
| [0013](0013-valores-propios-de-cada-app.md) | Valores propios de cada app en la configuración | Aceptado |
| [0014](0014-periodos-calculados.md) | Periodos calculados y numerados | Aceptado |
| [0015](0015-monitoreo-de-errores.md) | Monitoreo de errores con Sentry | Aceptado |
| [0016](0016-indices-de-cards-y-transactions.md) | Índices de las tablas de `cards` y `transactions` | Aceptado |
| [0017](0017-token-de-captura.md) | Token de captura | Aceptado |
| [0018](0018-recepcion-de-notificaciones.md) | Recepción de notificaciones | Propuesto |

## Cómo escribir uno

1. Copia la estructura de un ADR existente con el siguiente número libre.
2. Usa el estado **Propuesto** mientras se discute en su PR. El dueño lo acepta al fusionarlo, salvo que se escriba antes que su código, como los de la Fase 2.
3. Un ADR escrito antes que su código se fusiona como **Propuesto**: el equipo ya lo sigue, pero todavía puede corregirse si el código muestra un problema. Al cerrar la fase, el dueño lo acepta o lo reemplaza.
4. Un ADR aceptado no se edita: si la decisión cambia, escribe otro que lo **reemplace** y enlázalos.

Una regla de ArchUnit que estorba se cambia con un ADR, nunca desactivándola.
