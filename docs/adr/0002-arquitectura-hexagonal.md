# ADR 0002: arquitectura hexagonal dentro de cada módulo

- **Estado:** aceptado
- **Fecha:** 21 de diciembre de 2026
- **Decide:** el dueño, como Tech Lead

## Contexto

Las reglas que dan valor a la app son de dominio: a qué periodo pertenece una compra, cómo se reparten los meses sin intereses, cuándo dos notificaciones son la misma compra. Deben probarse rápido y sin base de datos, y no deben cambiar cuando cambie Spring, JPA, el proveedor de IA o el banco.

## Decisión

Cada módulo usa estos paquetes, y `ArchitectureTests` falla si una clase rompe las reglas:

| Paquete | Contenido | Puede usar |
|---|---|---|
| `<módulo>` | API pública para otros módulos | Java y anotaciones básicas de Spring |
| `<módulo>.domain` | Reglas de negocio | Solo Java y su propio dominio |
| `<módulo>.application` | Casos de uso y puertos | Dominio, transacciones y eventos de Spring |
| `<módulo>.adapter` | Web, IA y otra tecnología | Todo, menos persistencia |
| `<módulo>.adapter.persistence` | Acceso a la base | JPA, JDBC y Flyway |

Las reglas son listas de lo permitido, no de lo prohibido: una tecnología nueva falla hasta que alguien decida dónde va. Los puertos usan tipos propios de paginación, no los de Spring Data. Los eventos son `record` con campos `UUID`, por la decisión de privacidad de [RP-02](../threat-model.md).

## Alternativas

- **Capas clásicas** (controlador, servicio, repositorio): menos clases, pero el dominio termina dependiendo de las entidades JPA.
- **Hexagonal sin pruebas de arquitectura:** igual de limpia el primer día, pero nada impide que se degrade.
- **Clean Architecture con más capas:** más ceremonia de la que necesita un proyecto de una persona.

## Consecuencias

- El dominio se prueba con JUnit puro, en milisegundos. El umbral de cobertura del 80% aplica solo a `domain` y `application` ([CONTRIBUTING.md](../../CONTRIBUTING.md#quality-gates)).
- Hay que mapear entre entidades JPA y objetos de dominio. Es el costo aceptado.
- Cambiar de proveedor de IA o de base afecta solo a un adaptador.
- Las reglas no ven qué tablas nombra una consulta SQL ni la lógica que alguien ponga en la API pública: eso se revisa en cada PR.
