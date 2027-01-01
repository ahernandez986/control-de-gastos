# Control de Gastos

**Español** · [English](README.md)

[![Backend](https://github.com/ahernandez986/control-de-gastos/actions/workflows/backend.yml/badge.svg)](https://github.com/ahernandez986/control-de-gastos/actions/workflows/backend.yml)
[![Mobile](https://github.com/ahernandez986/control-de-gastos/actions/workflows/mobile.yml/badge.svg)](https://github.com/ahernandez986/control-de-gastos/actions/workflows/mobile.yml)
[![CodeQL](https://github.com/ahernandez986/control-de-gastos/actions/workflows/codeql.yml/badge.svg)](https://github.com/ahernandez986/control-de-gastos/actions/workflows/codeql.yml)
[![Quality Gate](https://sonarcloud.io/api/project_badges/measure?project=ahernandez986_control-de-gastos&metric=alert_status)](https://sonarcloud.io/project/overview?id=ahernandez986_control-de-gastos)

App personal que registra las compras con tarjeta de crédito a partir de las notificaciones del banco y muestra el gasto por periodo de corte, incluidos los meses sin intereses. También es un proyecto público de portafolio: lo construye una persona que dirige a un equipo de agentes de Claude Code, con costo de $0.

## Estado

**Las fases 1 a 5 están terminadas: la base del proyecto, el login, las tarjetas con movimientos a mano, los meses sin intereses y la captura automática.** La app entra con Google o con un demo lleno de datos inventados. Registra compras y devoluciones a mano, las suma por corte y avisa del límite de gasto, del corte y del pago. Una compra se puede poner de 3 a 24 meses, y cada corte solo cuenta su mensualidad. Atajos envía las notificaciones de Banamex y Banorte, y la app registra la compra con la categoría que la persona eligió para ese comercio. Lo que no puede registrar sola espera a la persona. La [guía](docs/shortcut-setup.md) explica cómo conectarlo. Consulta las [fases](docs/PROYECTO.md#13-fases).

El login es también un [repositorio plantilla](https://github.com/ahernandez986/expo-spring-login-template), para empezar otras apps con Expo y Spring Boot.

## Arquitectura

```mermaid
flowchart LR
  N[Notificación del banco] --> S[Atajos de iOS]
  S -->|token de captura| API[API en Java]
  APP[App en Expo] <-->|JWT| API
  API --> DB[(PostgreSQL)]
  API <-->|OIDC| G[Google]
  API -->|solo el comercio| AI[Gemini]
```

Es un monolito modular con ocho módulos, cada uno con arquitectura hexagonal. Las pruebas fallan si un módulo entra en otro o si el dominio depende de un framework. Los módulos se comunican con eventos que se guardan en la misma transacción que el cambio.

| Parte | Tecnología |
|---|---|
| Backend | Java 25, Spring Boot 4.2, Spring Modulith, Flyway |
| App | Expo SDK 58, React Native, TypeScript |
| Base de datos | PostgreSQL 18: Docker en local y en CI, Neon en producción |
| API | Contrato OpenAPI, errores con Problem Details y cliente TypeScript generado |
| Hosting | Render, plan gratuito |

## Inicio rápido

Necesitas Docker con Compose. Java y Node solo hacen falta para las pruebas y la app.

```bash
git clone https://github.com/ahernandez986/control-de-gastos.git
cd control-de-gastos
cp .env.example .env    # luego pon cualquier valor local en DB_PASSWORD
docker compose up --build
```

Compruébalo en <http://localhost:8080/actuator/health>. Debe responder `{"groups":["liveness","readiness"],"status":"UP"}`.

### Abrir la app en un iPhone

Necesitas Node 24 y un iPhone con Expo Go para el SDK 58, en la misma red que la computadora. En iPhone, Expo Go también pide una cuenta gratuita de Expo.

```bash
cd mobile
npm ci --ignore-scripts
npx expo login   # la misma cuenta que usas en Expo Go
npm start        # luego escanea el código QR con la cámara
```

El backend solo acepta conexiones de la propia computadora. Para llegar desde el teléfono, abre su puerto a tu red, solo si confías en ella:

```bash
BACKEND_BIND=0.0.0.0 docker compose up --build   # desde la raíz
```

La base de datos sigue cerrada, y el siguiente arranque sin la variable vuelve a cerrar el backend. Por defecto la app busca el backend en el puerto 8080 de la computadora; para usar otra dirección, copia `mobile/.env.example` a `mobile/.env`.

Con un backend local, el teléfono solo puede usar el demo. Google necesita un backend con HTTPS, configurado como explica [CONTRIBUTING.md](CONTRIBUTING.md#google-login).

## Pruebas

Necesitas Java 25 y Docker para el backend, y Node 24 para la app.

```bash
(cd backend && ./mvnw verify)   # pruebas con PostgreSQL 18 real y umbral de cobertura del 80%
scripts/smoke-test.sh           # levanta todo con Docker Compose y lo comprueba
(cd mobile && npm ci --ignore-scripts && npm run typecheck && npm run lint && npm test)
scripts/check-api-client.sh     # comprueba que el cliente TypeScript coincide con el contrato
```

CI además ejecuta CodeQL, gitleaks y un análisis de SonarQube Cloud.

## Documentación

| Documento | Contenido |
|---|---|
| [CONTRIBUTING.md](CONTRIBUTING.md) | Flujo de trabajo, reglas de módulos, contrato de la API, umbrales de calidad y protección de `main` (en inglés) |
| [SECURITY.md](SECURITY.md) | Cómo reportar una vulnerabilidad y qué requisitos de OWASP se cubren (en inglés) |
| [docs/adr/](docs/adr/README.md) | Decisiones de arquitectura |
| [docs/threat-model.md](docs/threat-model.md) | Análisis STRIDE y riesgos aceptados |
| [docs/ai-team.md](docs/ai-team.md) | Cómo se dirigió a los agentes, qué encontraron las revisiones y qué salió mal |
| [docs/PROYECTO.md](docs/PROYECTO.md) | Especificación completa |
| [api/openapi.yaml](api/openapi.yaml) | Contrato de la API |

## Licencia

[MIT](LICENSE). La app no está afiliada a ningún banco.
