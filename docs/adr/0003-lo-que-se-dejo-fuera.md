# ADR 0003: sin microservicios, Kubernetes, Redis ni NATS

- **Estado:** aceptado
- **Fecha:** 21 de diciembre de 2026
- **Decide:** el dueño, como Tech Lead

## Contexto

Estas tecnologías aparecen en muchos portafolios. La pregunta no es si se saben usar, sino si resuelven un problema de esta app. La app tiene un usuario principal, unas decenas de compras al mes, costo de $0 y un servidor gratuito de 512 MB que se duerme.

## Decisión

| Tecnología | Por qué no | Qué se usa en su lugar | Cuándo reconsiderarla |
|---|---|---|---|
| Microservicios | Agregan red, despliegues y fallas parciales sin un beneficio para un equipo de una persona. Las 750 horas gratuitas de Render al mes alcanzan para un solo servicio encendido todo el mes. | Monolito modular ([ADR 0001](0001-monolito-modular.md)) | Si un módulo necesita escalar o desplegarse por separado de forma medible |
| Kubernetes | No hay un clúster gratuito razonable, y un solo contenedor no necesita orquestación. | Un contenedor en Render y Docker Compose en local | Si hay varios servicios con necesidades de escalado distintas |
| Redis | No hay datos calientes que cachear ni sesiones en memoria: los tokens de renovación viven en PostgreSQL como hash. Un servidor más consumiría el plan gratuito. | PostgreSQL; caché en memoria si una medición lo justifica | Si una consulta medida con `EXPLAIN ANALYZE` no alcanza su meta con índices |
| NATS u otro broker | Los eventos viven dentro de un proceso. El outbox en PostgreSQL ya los hace durables, sin otro servicio que mantener. | Eventos de Spring Modulith con outbox JDBC | Si los eventos deben salir del proceso hacia otro sistema |

También quedan fuera, por costo, Secure Enclave, App Attest y el cifrado por columna, porque requieren compilación nativa o la cuenta de Apple de 99 USD ([especificación, sección 2](../PROYECTO.md)).

## Consecuencias

- Menos piezas que fallen, que actualizar y que proteger.
- Para mostrar criterio, el repositorio documenta por qué no se usan, en vez de usarlas sin necesidad.
- Si una condición de la tabla se cumple, la decisión se revisa con un RFC y un ADR nuevo.
