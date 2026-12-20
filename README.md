# Control de Gastos

Personal app that records credit card purchases from bank notifications and shows spending by statement period. Work in progress: only the minimal backend and app exist so far.

## Run the backend

You need Docker with Compose.

```bash
cp .env.example .env   # then set DB_PASSWORD to any local value
docker compose up --build
```

Check it at <http://localhost:8080/actuator/health>.

## Run the app

You need Node 24 and an iPhone with Expo Go for SDK 58, on the same network as the computer.

```bash
cd mobile
npm ci --ignore-scripts
npm start   # then scan the QR code with the camera
```

Expo Go on an iPhone also needs a free Expo account: run `npx expo login` on the computer and sign in to Expo Go with the same account.

The backend only accepts connections from the computer. To reach it from the phone, open its port to your network, only on one you trust:

```bash
BACKEND_BIND=0.0.0.0 docker compose up --build   # from the root
```

The database stays closed, and the next start without the variable closes the backend again.

By default the app looks for the backend on port 8080 of the computer. To use another address, copy `mobile/.env.example` to `mobile/.env`.

## Test

You need Java 25 and Docker for the backend, and Node 24 for the app.

```bash
cd backend && ./mvnw verify   # tests with a real PostgreSQL 18
scripts/smoke-test.sh         # from the root: starts the full stack and checks it
(cd mobile && npm run typecheck && npm run lint && npm test)
scripts/check-api-client.sh   # from the root, with Node 24: checks the generated TypeScript client
```

The API contract is [api/openapi.yaml](api/openapi.yaml).

See [CONTRIBUTING.md](CONTRIBUTING.md) for the workflow and [docs/PROYECTO.md](docs/PROYECTO.md) for the specification (Spanish).
