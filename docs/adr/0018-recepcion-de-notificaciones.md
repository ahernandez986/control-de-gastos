# ADR 0018: recepción de notificaciones

- **Estado:** aceptado por el dueño el 1 de enero de 2027
- **Fecha:** 30 de diciembre de 2026
- **Decide:** el dueño, como Tech Lead

## Contexto

Atajos manda cada notificación una sola vez y nadie mira la respuesta. Si el servidor la pierde, la compra se pierde. También puede mandarla dos veces, y su texto trae datos financieros que solo se pueden guardar 30 días.

## Decisión

**Dos transacciones en la misma petición.** La primera comprueba el token y guarda el texto como pendiente, con el motivo `NOT_READ`. La segunda lo interpreta y registra la compra o cambia el motivo. Si la segunda falla, se deshace completa, el texto sigue pendiente y Sentry avisa sin datos personales. Las dos usan el token como pide el [ADR 0017](0017-token-de-captura.md), así que las capturas de una persona van de una en una.

**La compra pasa por las mismas reglas que una manual.** `ingestion` pide la tarjeta a `cards` y el registro a `transactions`, por sus interfaces públicas. Un rechazo esperado, como una cuenta archivada, regresa como un valor y no como una excepción, para no deshacer la transacción.

**Qué es un reenvío.** Banco, tarjeta, autorización, monto y día de la compra iguales. Se busca con el usuario bloqueado, y un índice único lo respalda. Si el servidor se detuvo antes de leer una copia, el reenvío la reemplaza. Un reenvío no revive una compra que la persona borró. Un texto que no se entiende es un reenvío si es idéntico y trae fecha y hora; sin ellas se guardan los dos, porque pueden ser dos compras. Banorte y las cancelaciones no traen autorización: ahí se comparan el comercio y el segundo de la operación, con su propio índice único.

**Una terminación en varias cuentas.** Gana la única tarjeta activa de una cuenta sin archivar. Si hay varias, queda pendiente. Una tarjeta desactivada, si es la única, sí registra: el banco ya hizo el cargo.

**El nombre de la persona se quita antes de guardar.** Banorte saluda con el nombre completo. El saludo se corta con cualquier texto, aunque el resto no se entienda. Si no hay un salto de línea que lo separe, se quitan las palabras que parecen un nombre: ante la duda se pierde texto, no privacidad.

**Una cancelación cambia la compra, no crea otro movimiento.** `ingestion` busca las tarjetas con esa terminación y pide la cancelación a `transactions`, que la hace solo si hay una compra en los 30 días anteriores con esa tarjeta, monto y comercio, y sin devoluciones. La fecha del mensaje debe ser de los últimos 7 días: la escribe quien lo manda, y sin ese límite alcanzaría cortes viejos. En otro caso espera a la persona, y al completarla es una devolución. La compra cancelada sigue visible, no suma en ningún total y solo se puede borrar. Es lo único que el token de captura puede cambiar.

**Lo que no es de crédito no se conserva.** Los depósitos y los cargos a cuenta de cheques se borran en cuanto se reconocen.

**La respuesta solo dice `RECORDED`, `PENDING` o `IGNORED`.** Quien robe el token no puede leer nada con ella.

**La limpieza de los 30 días sigue el [ADR 0009](0009-purga-sin-sondeo.md)**, que la dejó para esta fase. Lo resuelto se borra. Lo pendiente pierde el texto y la autorización, y conserva lo reconocido, sin un comercio que parezca un número de tarjeta. Se agregan dos cosas:

- `auth` pide a los demás módulos que borren lo suyo, por la interfaz `ExpiredModuleData`.
- Una captura válida también dispara la limpieza. Quien solo captura no manda un token de acceso, y su texto duraría de más.

**Lo pendiente lo resuelve la persona**, una sola vez, con su sesión. Completarlo registra un movimiento con las mismas reglas que uno manual, y el identificador de la notificación es el de la solicitud: dos teléfonos registran uno. Descartarlo no registra nada. Repetir lo mismo no cambia nada, y resolverlo de otra forma se rechaza.

- Lo resuelto conserva lo que escribió el banco hasta la limpieza de los 30 días, para que un reenvío no lo reviva. Un texto idéntico, con fecha y hora, cuenta como reenvío aunque nadie lo haya entendido.
- Si la persona lo resuelve mientras se interpreta, gana la persona.
- El texto original solo se entrega si falta el monto o el comercio, y nunca después de 30 días, aunque la limpieza no haya corrido.

**Límites**, que se suman a los del [ADR 0007](0007-limites-en-memoria.md):

| Por IP | Global | Por token | Guardadas por usuario |
|---|---|---|---|
| 30 en 10 min | 120 en 10 min | 30 en 10 min | 200 al día |

## Alternativas

- **Una sola transacción:** un error al interpretar perdería también el texto.
- **Procesar después, con reintentos:** descartado en la especificación. El texto es corto y un reintento da el mismo resultado.
- **Comparar solo el texto:** los espacios pueden cambiar entre un envío y otro.
- **Mandar también título, subtítulo y hora de llegada:** el título no sirve para clasificar, el texto trae la hora de la compra y el servidor sabe cuándo llegó. Son datos de más.

- **Registrar la cancelación como una devolución ligada:** el total queda igual, pero la compra contaría en su corte y la devolución en otro, y el banco no cobró ninguna.
- **Que la persona confirme cada cancelación:** evita que el token de captura cambie algo, a cambio de trabajo en cada una.

## Consecuencias

- Una cancelación baja el total del corte de la compra, aunque ya haya cerrado. Si el banco la cobró y la abonó en el siguiente, los dos cortes difieren del estado de cuenta.
- El nombre que escribió el banco se borra a los 30 días, así que una compra renombrada puede no encontrarse el último día. La cancelación queda por revisar.
- Si una compra no llegó y hay otra idéntica en 30 días, se cancela la otra. Se corrige borrándola y capturándola a mano.
- Quien tenga el token de captura y conozca terminación, monto y comercio puede cancelar esa compra, y saber por la respuesta si existía.
- Una compra registrada a mano y también por Atajos queda dos veces.
- Al llegar a un límite, la notificación se pierde, porque Atajos no la repite.
- Un reenvío después de 30 días se registra otra vez.
- Completar o descartar no se puede deshacer. Lo completado se edita o se borra como cualquier movimiento.
- Un aviso de privacidad que cambie la captura debe impedirla hasta que se acepte. Hoy ninguno la cambia, así que no hay código para eso: se agrega con ese aviso.

## Cuándo revisarla

Si el banco cambia el texto, si las capturas se pierden por los límites, o si las compras repetidas a mano resultan comunes.
