# ADR 0009: purga de datos vencidos sin sondeo

- **Estado:** propuesto
- **Fecha:** 21 de diciembre de 2026
- **Decide:** el dueño, como Tech Lead

## Contexto

La Fase 2 guarda datos con vencimiento: usuarios demo (24 horas), eventos de seguridad (90 días), códigos de login (60 segundos), permisos de reautenticación (5 minutos) y tokens de renovación (30 días desde su último uso).

Lo habitual es una tarea programada. Aquí no conviene: Neon da 100 horas de cómputo al mes y solo se suspende tras 5 minutos sin actividad, y Render duerme el servicio a los 15 minutos, así que una tarea interna ni siquiera correría a su hora.

## Decisión

**Vencer y borrar son cosas distintas.** Un dato vencido deja de servir en ese instante, porque cada uso compara su fecha. Borrar la fila es limpieza y puede tardar.

La limpieza aprovecha momentos en que la base ya está despierta:

| Dato | Cuándo se borra |
|---|---|
| Eventos de seguridad de más de 90 días | Al arrancar y al escribir un evento nuevo |
| Usuarios demo vencidos, con sus datos | Al arrancar y durante una petición, como máximo una vez por hora |
| Códigos y permisos vencidos | Igual que los usuarios demo |
| Sesiones cerradas o vencidas, con todos sus tokens de renovación | Igual que los usuarios demo |
| Usuarios que no terminaron el login, a las 24 horas de crearse | Igual que los usuarios demo |

- No hay tareas programadas, sondeos ni un cron de GitHub Actions que despierte el servicio.
- Las purgas son idempotentes y trabajan por lotes pequeños, para no alargar la petición que las dispara. Si una falla, se registra sin datos personales y esa petición continúa.
- La hora sale de un reloj inyectado, para probar los vencimientos sin esperar.
- **Un token de renovación ya rotado se conserva mientras viva su sesión**, aunque él ya haya vencido. La sesión se extiende con cada uso: si se borrara a los 30 días, un ladrón que siga renovando no sería detectado cuando la víctima vuelva a abrir la app. Reutilizarlo revoca la sesión, vencido o no.
- Una sesión vencida no aparece entre las activas, aunque su fila todavía exista.
- Al purgar un usuario demo también se publica `UserDeletedEvent`, para que los demás módulos borren lo suyo ([ADR 0011](0011-borrado-de-cuenta-entre-modulos.md)). No se registra el evento de seguridad "cuenta borrada", porque nadie la borró.
- **Un usuario que no terminó el login** es el que no es demo, nunca aceptó un aviso y no tiene sesiones ni códigos vigentes. Existe porque el usuario se crea al volver de Google y el aviso se acepta después, en el canje. Se borra con una sola sentencia que comprueba todo a la vez, para no eliminar a quien está entrando en ese momento. Si vuelve, empieza con una cuenta nueva. No publica `UserDeletedEvent`: sin aviso aceptado, la API no le dejó crear datos en otros módulos.

## Alternativas

- **`@Scheduled` en el backend:** mantiene despierto a Neon y no corre con el servicio dormido.
- **Un cron de GitHub Actions:** puntual, pero despierta Render y Neon todos los días, y necesita otra credencial. El dueño lo descartó.
- **`pg_cron` en Neon:** solo corre con el cómputo activo, y dejaría una regla fuera del código y de las pruebas.
- **No borrar y solo ocultar:** incumple los plazos de conservación que promete el aviso de privacidad.

## Consecuencias

- Una fila demo vencida puede durar más de lo previsto si nadie usa el servicio ([RA-05](../threat-model.md#ra-05-filas-demo-vencidas-que-tardan-en-borrarse)). Lo mismo pasa con los eventos de más de 90 días. Ninguno se puede usar ni consultar.
- El aviso de privacidad (tarea 2.12) debe describir los plazos sin prometer un borrado al minuto.
- Las tablas necesitan índices por fecha de vencimiento, para que la purga no las recorra completas.
- El borrado del texto de las notificaciones a los 30 días (Fase 5) puede seguir este patrón, pero se decide en esa fase, porque son datos reales.

## Cuándo revisarla

Si un plazo legal exige borrar en una fecha exacta, o si el proyecto pasa a una base que no se suspende.
