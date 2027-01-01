# Control de Gastos

[Español](README.es.md) · **English**

[![Backend](https://github.com/ahernandez986/control-de-gastos/actions/workflows/backend.yml/badge.svg)](https://github.com/ahernandez986/control-de-gastos/actions/workflows/backend.yml)
[![Mobile](https://github.com/ahernandez986/control-de-gastos/actions/workflows/mobile.yml/badge.svg)](https://github.com/ahernandez986/control-de-gastos/actions/workflows/mobile.yml)
[![CodeQL](https://github.com/ahernandez986/control-de-gastos/actions/workflows/codeql.yml/badge.svg)](https://github.com/ahernandez986/control-de-gastos/actions/workflows/codeql.yml)
[![Quality Gate](https://sonarcloud.io/api/project_badges/measure?project=ahernandez986_control-de-gastos&metric=alert_status)](https://sonarcloud.io/project/overview?id=ahernandez986_control-de-gastos)

Personal app that records credit card purchases from bank notifications and shows spending by statement period, including interest-free installments. It is also a public portfolio project, built by one person directing a team of Claude Code agents, at $0 cost.

## Status

**Phases 1 to 5 are complete: the foundation, the login, cards with manual transactions, interest-free installments, and automatic capture.** The app signs in with Google or with a demo full of invented data. It records purchases and refunds by hand, adds them up by statement period, and warns about the spending limit, the cutoff and the payment. A purchase can be spread over 3 to 24 months, and each period only counts its installment. iOS Shortcuts sends the notifications of Banamex and Banorte, and the app records the purchase with the category that the person chose for that merchant. Whatever it cannot record alone waits for the person. The [guide](docs/shortcut-setup.md) (Spanish) explains how to connect it. See the [phases](docs/PROYECTO.md#13-fases) (Spanish).

The login is also a [template repository](https://github.com/ahernandez986/expo-spring-login-template), to start other apps with Expo and Spring Boot.

## Architecture

```mermaid
flowchart LR
  N[Bank notification] --> S[iOS Shortcuts]
  S -->|capture token| API[Java API]
  APP[Expo app] <-->|JWT| API
  API --> DB[(PostgreSQL)]
  API <-->|OIDC| G[Google]
  API -->|merchant name only| AI[Gemini]
```

A modular monolith with eight modules, each one hexagonal. Tests fail if a module reaches into another or if the domain depends on a framework. Modules talk through events stored in the same transaction as the change.

| Part | Technology |
|---|---|
| Backend | Java 25, Spring Boot 4.2, Spring Modulith, Flyway |
| App | Expo SDK 58, React Native, TypeScript |
| Database | PostgreSQL 18: Docker locally and in CI, Neon in production |
| API | OpenAPI contract, Problem Details errors and a generated TypeScript client |
| Hosting | Render, free plan |

## Quick start

You need Docker with Compose. Java and Node are only needed to run the tests and the app.

```bash
git clone https://github.com/ahernandez986/control-de-gastos.git
cd control-de-gastos
cp .env.example .env    # then set DB_PASSWORD to any local value
docker compose up --build
```

Check it at <http://localhost:8080/actuator/health>. It should answer `{"groups":["liveness","readiness"],"status":"UP"}`.

### Run the app on an iPhone

You need Node 24, and an iPhone with Expo Go for SDK 58 on the same network as the computer. Expo Go on an iPhone also needs a free Expo account.

```bash
cd mobile
npm ci --ignore-scripts
npx expo login   # the same account you use in Expo Go
npm start        # then scan the QR code with the camera
```

The backend only accepts connections from the computer. To reach it from the phone, open its port to your network, only on one you trust:

```bash
BACKEND_BIND=0.0.0.0 docker compose up --build   # from the root
```

The database stays closed, and the next start without the variable closes the backend again. By default the app looks for the backend on port 8080 of the computer; to use another address, copy `mobile/.env.example` to `mobile/.env`.

Against a local backend, the phone can only use the demo. Google needs a backend with HTTPS, set up as [CONTRIBUTING.md](CONTRIBUTING.md#google-login) explains.

## Test

You need Java 25 and Docker for the backend, and Node 24 for the app.

```bash
(cd backend && ./mvnw verify)   # tests with a real PostgreSQL 18 and an 80% coverage gate
scripts/smoke-test.sh           # starts the full stack with Docker Compose and checks it
(cd mobile && npm ci --ignore-scripts && npm run typecheck && npm run lint && npm test)
scripts/check-api-client.sh     # checks that the TypeScript client matches the contract
```

CI also runs CodeQL, gitleaks and a SonarQube Cloud analysis.

## Documentation

| Document | Contents |
|---|---|
| [CONTRIBUTING.md](CONTRIBUTING.md) | Workflow, module rules, API contract, quality gates and protection of `main` |
| [SECURITY.md](SECURITY.md) | How to report a vulnerability and which OWASP requirements are covered |
| [docs/adr/](docs/adr/README.md) | Architecture decisions (Spanish) |
| [docs/threat-model.md](docs/threat-model.md) | STRIDE analysis and accepted risks (Spanish) |
| [docs/ai-team.md](docs/ai-team.md) | How the agents were directed, what reviews found and what went wrong (Spanish) |
| [docs/PROYECTO.md](docs/PROYECTO.md) | Full specification (Spanish) |
| [api/openapi.yaml](api/openapi.yaml) | API contract |

## License

[MIT](LICENSE). The app is not affiliated with any bank.
