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

## Riesgos por aceptar

### RP-01: agentes de desarrollo con shell

- **Estado:** pendiente de decisión del dueño.
- **Riesgo:** `backend`, `mobile` y `qa` necesitan un shell para ejecutar pruebas, y con él pueden escribir fuera de sus carpetas. El repositorio es público: un issue o comentario ajeno podría contener instrucciones dirigidas a un agente.
- **Controles:**
  - `security` no tiene shell ni edición. `cto` y `product` solo usan una lista corta de opciones de `gh issue`, sin leer archivos ni acceder a otros repositorios.
  - Los permisos de Claude Code siguen aplicando a cada comando.
  - Todo cambio llega por PR, con CI y revisión del dueño.
- **Riesgo restante:** el límite por carpetas evita errores, pero no contiene a un agente con shell que siga instrucciones maliciosas.
- **Verificación:** `.claude/hooks/test_agent_guard.py`, también en CI.
