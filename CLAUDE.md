# Control de Gastos

La especificación es `docs/PROYECTO.md`. Léela antes de planear; aquí no se copia.

## Cómo trabajar

- El dueño es el Tech Lead: aprueba planes y fusiona los PR.
- Trabajar por fases y esperar su aprobación antes de pasar a la siguiente.
- No cambiar nada marcado **[Decidido]** sin preguntarle. Si algo contradice la especificación, preguntar.
- Un PR por tarea, con plantilla y commits convencionales pequeños. Flujo en `CONTRIBUTING.md`.
- Ninguna tarea termina sin pruebas que pasen. Informar qué cambió, qué pasó y qué falta.
- Registrar en `docs/ai-team.md` las decisiones y revisiones importantes de cada fase.

## Datos y secretos

El repositorio es público.

- Nunca agregar estados de cuenta, capturas ni notificaciones reales, aunque el dueño los mencione. Tampoco montos, fechas de corte o terminaciones reales: usar ejemplos inventados.
- Nunca subir claves ni tokens. Ejecutar gitleaks antes de cada push.
- No registrar en logs textos de notificaciones, tokens ni correos.
- Los eventos internos llevan solo identificadores.

## Código

- Código, commits y README principal en inglés; app en español.
- Arquitectura hexagonal por módulo: el dominio no depende de Spring ni de JPA. Si una regla de ArchUnit estorba, proponer un ADR; no desactivarla.
- Cambios de base de datos solo con Flyway.
- El archivo OpenAPI es la fuente de verdad de la API.
- Dinero con `BigDecimal` y `NUMERIC(12,2)`. Zona horaria: `America/Mexico_City`.
- Toda consulta de datos personales filtra por el usuario autenticado.
- PostgreSQL usa la misma versión mayor en local, CI y producción.
