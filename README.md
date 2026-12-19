# Control de Gastos

Personal app that records credit card purchases from bank notifications and shows spending by statement period. Work in progress: only the minimal backend exists so far.

## Run the backend

You need Docker with Compose.

```bash
cp .env.example .env   # then set DB_PASSWORD to any local value
docker compose up --build
```

Check it at <http://localhost:8080/actuator/health>.

## Test

You need Java 25 and Docker.

```bash
cd backend && ./mvnw verify   # tests with a real PostgreSQL 18
scripts/smoke-test.sh         # from the root: starts the full stack and checks it
scripts/check-api-client.sh   # from the root, with Node 24: checks the generated TypeScript client
```

The API contract is [api/openapi.yaml](api/openapi.yaml).

See [CONTRIBUTING.md](CONTRIBUTING.md) for the workflow and [docs/PROYECTO.md](docs/PROYECTO.md) for the specification (Spanish).
