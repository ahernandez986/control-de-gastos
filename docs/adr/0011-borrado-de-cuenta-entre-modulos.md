# ADR 0011: borrado de cuenta entre módulos

- **Estado:** propuesto
- **Fecha:** 21 de diciembre de 2026
- **Decide:** el dueño, como Tech Lead

## Contexto

Borrar la cuenta elimina los datos del usuario de forma definitiva. En la Fase 2 todos están en tablas de `auth`. Desde la Fase 3 habrá tarjetas, compras y notificaciones en otros módulos, y cada módulo es dueño de sus tablas ([ADR 0001](0001-monolito-modular.md)): `auth` no puede borrarlas con SQL ni conocerlas.

## Decisión

**Dentro de `auth`, una sola transacción.** Con un permiso de reautenticación válido ([ADR 0006](0006-reautenticacion.md)) se borran el usuario, sus identidades, sesiones, tokens de renovación, códigos y eventos. Las llaves foráneas de `auth` borran en cascada desde `users`.

**Hacia los demás módulos, un evento.** En esa misma transacción se publica `UserDeletedEvent`, solo con el UUID del usuario. Cada módulo lo escucha y borra lo suyo.

- El outbox guarda una entrega por cada módulo que escucha. Si uno falla, su entrega se retoma al arrancar.
- Cada borrado es idempotente, porque un evento puede llegar dos veces.
- Las tablas de otros módulos guardan el UUID del usuario **sin llave foránea** hacia `users`, para no atar sus esquemas. Cada módulo que guarde datos personales debe incluir su borrado y una prueba en la misma tarea que crea la tabla.
- En la Fase 2 nadie escucha todavía, así que el outbox no guarda nada. Una prueba comprueba que el evento se publica.

**Lo que queda.** Un evento de seguridad "cuenta borrada", con `user_id`, sesión y dispositivo nulos, durante 90 días. Solo dice que se borró una cuenta y cuándo, no cuál.

**Efecto inmediato.** El usuario entra a la lista de revocación ([ADR 0008](0008-revocacion-en-memoria.md)), así que sus tokens dejan de servir en la siguiente petición. Repetir el borrado no causa un error ni otro evento.

## Alternativas

- **Cascada desde `users` en todas las tablas:** una transacción y ningún rastro pendiente, pero une los esquemas de todos los módulos con `auth` y omite la lógica de cada uno. Es la opción más sencilla y la primera que se retomaría si los eventos dieran problemas.
- **`auth` llama a la API de cada módulo:** borrado inmediato, pero `auth` dependería de todos ellos y todos dependen de `auth`: un ciclo que las pruebas de arquitectura rechazan.
- **Marcar la cuenta como borrada y limpiar después:** permite arrepentirse, pero conserva datos personales que el usuario pidió eliminar.

## Consecuencias

- Desde la Fase 3, los datos de otros módulos pueden tardar un momento en borrarse, o hasta el siguiente arranque si un módulo falla. Nadie puede consultarlos, porque el usuario ya no puede entrar.
- Mientras una entrega siga pendiente, el outbox conserva el UUID de la cuenta borrada. Se elimina al terminar.
- Una escritura que ya estaba en curso podría guardar una fila después del borrado. La Fase 3 debe cubrir ese caso con una prueba.
- Los respaldos de Neon conservan los datos hasta que vencen. El aviso de privacidad lo explica.
- Si la misma persona vuelve a entrar con Google, empieza con una cuenta nueva y vacía.

## Cuándo revisarla

Al crear la primera tabla con datos personales fuera de `auth`, en la Fase 3.
