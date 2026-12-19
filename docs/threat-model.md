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
