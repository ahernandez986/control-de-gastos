# Modelo de amenazas

Versión inicial: registra los riesgos ya aceptados. El análisis STRIDE se agrega en la tarea 1.11 y se actualiza al cerrar cada fase.

## Riesgos aceptados

### RA-01: regreso del login por `exp://` en producción

- **Estado:** aceptado por el dueño el 19 de diciembre de 2026, mientras la app se distribuya con Expo Go.
- **Riesgo:** `exp://` pertenece a Expo Go, no a esta app. Otro proyecto abierto en Expo Go podría recibir el código de regreso.
- **Controles obligatorios:**
  - Lista de URL exactas, sin comodines ni prefijos.
  - PKCE obligatorio: el código no sirve sin el verificador.
  - Código de un solo uso, con vigencia de 60 segundos y guardado como hash.
  - Ningún token en la URL de regreso.
- **Riesgo restante:** PKCE protege un código interceptado, pero no impide que un proyecto malicioso inicie su propio login e imite a la app.
- **Se elimina cuando:** exista compilación nativa. Entonces se retira `exp://` y se acepta solo el esquema propio.
- **Verificación:** pruebas de la Fase 2 para URL no listada, verificador ausente o incorrecto, código vencido y código reutilizado.

## Riesgos con controles

### RP-01: instrucciones maliciosas dirigidas a los agentes de desarrollo

- **Estado:** controles aprobados por el dueño el 19 de diciembre de 2026.
- **Riesgo:** el repositorio es público y un issue o comentario ajeno podría contener instrucciones para un agente.
  - `backend`, `mobile` y `qa` necesitan un shell para ejecutar pruebas, y con él pueden escribir fuera de sus carpetas.
  - `cto` y `product` pueden leer archivos locales y escribir issues: podrían publicar datos sin pasar por un PR.
- **Controles:**
  - `security` no tiene shell ni edición. `cto` y `product` solo usan una lista corta de opciones de `gh issue`, que no permite adjuntar archivos ni elegir otro repositorio.
  - Claude Code pide confirmación antes de crear, editar o comentar issues, y niega la lectura de `.env`, llaves y credenciales (`.claude/settings.json`).
  - Todo cambio de código llega por PR, con CI y revisión del dueño. Los issues y comentarios no pasan por ahí.
- **Riesgo restante:** el límite por carpetas evita errores, pero no contiene a un agente que siga instrucciones maliciosas. La confirmación cubre los comandos `gh issue`, no otras vías como `gh api` o `gh pr comment`. Un comando de shell también puede leer un archivo negado sin nombrarlo, por ejemplo desde un script.
- **Verificación:** `.claude/hooks/test_agent_guard.py`, también en CI.

### RP-02: texto sensible en eventos guardados o en logs

- **Estado:** controles implementados en la tarea 1.6.
- **Riesgo:** los eventos entre módulos se guardan en PostgreSQL hasta procesarse. Si llevaran el texto de una notificación, sobreviviría al borrado de 30 días. Un error de la base también podría copiarlo a los logs.
- **Controles:**
  - Los eventos son `record` con campos `UUID`. Las reglas de arquitectura lo comprueban en CI.
  - Los eventos terminados se borran.
  - El detalle de los errores de PostgreSQL, que puede incluir valores de la fila, no se registra.
  - Los mensajes de los errores inesperados en peticiones web se ocultan antes de llegar a los logs y a la respuesta. Se conservan el tipo de error y su ubicación en el código.
- **Riesgo restante:** un evento que siempre falla queda guardado sin fecha límite, solo con su identificador. La cola de errores llega en la Fase 5. El mensaje de un error en un listener sí llega a los logs, y un mensaje escrito en el código podría incluir texto; revisarlo en cada PR. El mensaje principal de PostgreSQL también puede citar un valor inválido; validar antes de convertir texto en SQL.
- **Verificación:** `OutboxTests`, `ArchitectureTests` y `ContractTests`.

### RP-03: robo de `SONAR_TOKEN` en CI

- **Estado:** controles implementados en la tarea 1.9.
- **Riesgo:** el token permite publicar análisis en SonarQube Cloud con la cuenta del dueño. Una dependencia comprometida que corra en las pruebas podría robarlo o alterar Maven para robarlo después.
- **Controles:**
  - El análisis corre en otro job, en una máquina limpia y sin la caché de Maven. Solo recibe las clases compiladas y el reporte de cobertura, que son datos y no se ejecutan.
  - Solo el paso del análisis recibe el token. Las acciones están fijadas por SHA y los permisos son de solo lectura.
  - Los PR desde forks y de Dependabot no reciben secretos y omiten el análisis.
- **Riesgo restante:** el job del análisis usa el `pom.xml` y el wrapper de Maven de la rama, así que una rama de este repositorio podría alterarlos. Solo el dueño puede crear ramas aquí. Código malicioso en las pruebas tampoco llega al token, pero podría alterar las clases o el reporte y falsear el resultado del análisis. El token es personal y caduca; el dueño tiene un recordatorio para renovarlo. Si SonarQube Cloud ofrece en el plan gratuito un token limitado a este proyecto, conviene cambiarlo.
- **Verificación:** revisión del workflow en cada PR que lo cambie.
