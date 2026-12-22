# Contributing

The owner acts as Tech Lead: approves plans, reviews and merges. Claude Code agents do part of the work. The specification is [docs/PROYECTO.md](docs/PROYECTO.md) (Spanish).

## Workflow

1. Start from an issue with acceptance criteria.
2. Create a branch, such as `feat/card-periods` or `docs/1.1-spec-corrections`.
3. Make small commits that follow [Conventional Commits](https://www.conventionalcommits.org/), in English.
4. Open one pull request per task and fill in the template.
5. The `qa` agent reviews every pull request. `security` also reviews those that touch authentication or sensitive data. Both post their findings as comments.
6. Resolve every conversation. The owner then merges.

## Backend structure

Each module in `backend/` uses these packages. Tests fail if a class breaks the rules.

| Package | Contents | May not use |
|---|---|---|
| `<module>` | Public API for other modules | Adapters, web or database |
| `<module>.domain` | Business rules | Anything except plain Java and domain classes |
| `<module>.application` | Use cases and ports | Any technology except a few Spring annotations and events |
| `<module>.adapter` | Web and other technology | Database or persistence classes, except in `adapter.persistence` |

A module can only use the public API of another one, without cycles, and cannot be opened with `@NamedInterface` or an open `@ApplicationModule`. Ports use their own paging types instead of Spring Data ones. Shared configuration and generated code also belong to the adapter of a module: web security and error responses live in `auth.adapter`. The rules cannot see which tables an SQL query names, so review that by hand. If a rule gets in the way, propose an ADR instead of disabling it.

### Events between modules

Publish a record such as `PurchaseConfirmedEvent` from the public API of its module, inside the transaction that makes the change. Its fields can only be `UUID` identifiers. Consume it with `@ApplicationModuleListener`.

An event stays in `event_publication` until its listener finishes. Unfinished events run again when the application starts, so a listener can receive the same event twice and must be idempotent. There is no polling, to let the database suspend. Retries with backoff while the application runs arrive in phase 5.

## Quality gates

`./mvnw verify` fails if a `domain` or `application` package has less than 80% line or branch coverage. Each package counts on its own, and packages without classes do not count. The build also fails if the tests ran without coverage data. The report is in `backend/target/site/jacoco/index.html`.

CI then sends the results to [SonarQube Cloud](https://sonarcloud.io/project/overview?id=ahernandez986_control-de-gastos) from a separate job, which comments on pull requests. That job is not required, so an outage does not block merges, but a failure shows in red. Pull requests from forks and Dependabot skip it with a warning, because they receive no secrets.

The gate only sees `domain` and `application`. The architecture rules keep classes in known layers, but logic placed in the public API of a module is not measured: keep it out in review.

## Dependencies and security scans

Dependabot proposes updates every Monday, a week after each release, and security updates as soon as an advisory exists. In `mobile/` it only proposes patches, and none for the packages that the Expo SDK pins: change those with `npx expo install --fix` when upgrading the SDK. In `api/` it skips TypeScript 7, which the client generator does not support yet. Dependabot pull requests skip the SonarQube Cloud analysis because they receive no secrets. Nothing merges automatically: read the diff, and take extra care with changes to `pom.xml`, `.mvn/`, `package-lock.json` or `.github/`.

Docker images are pinned by digest, and Dependabot updates the digests within the same major version. Tests read the PostgreSQL image from `docker-compose.yml`, so local runs, CI and tests use the same one.

CodeQL analyses Java, TypeScript, the workflows and the Python scripts on every pull request and every Monday. Fix or dismiss with a reason every high or critical alert before merging.

## API contract

[api/openapi.yaml](api/openapi.yaml) is the source of truth. To change the API:

1. Edit the contract. Errors use the shared `Problem` response (RFC 9457). List each error status that the app must handle, because `default` accepts any of them.
2. Regenerate the TypeScript client with `scripts/check-api-client.sh` (Node 24). The first run fails because the client changed; commit the new files in `mobile/src/api/generated` and never edit them by hand.
3. Implement the change in the backend and add a request for each new operation to `ContractTests`, with only the required fields. Never copy an exception message into a `ProblemDetail` or a `ResponseStatusException`; tests cannot detect it.

A contract can be merged before its code. Such operations go in the `NOT_BUILT` list of `ContractTests`, and the task that builds one removes it from there; the tests fail if a listed operation already answers, or if a missing one is not listed.

`ContractRulesTests` checks the file itself. Every operation needs an access token except a closed list, no token goes in a URL, every operation with a token declares 401 and 429, every 401 declares `WWW-Authenticate`, and every 429 and 503 declares `Retry-After`. A new public operation or URL parameter must be added to its lists, so that a review sees it. Do not extend a schema with `allOf`: the validator rejects the fields of the other part.

CI fails if a route is missing from the contract or the API, if a response does not match, or if the client is out of date. The generator has its own dependencies in `api/`, so they never reach the app.

## Mobile app

Add libraries with `npx expo install`, so their versions match the SDK, and only if they work in Expo Go. Keep the SDK at the version that Expo Go supports on the App Store. Anything named `EXPO_PUBLIC_` is visible in the app, so it can never hold a secret. Outside development the app only accepts an HTTPS address.

## Releases

Versions follow [Semantic Versioning](https://semver.org/) and are calculated from the commits by [release-please](https://github.com/googleapis/release-please). The whole repository shares one version.

1. After each merge to `main`, the `Release` workflow opens or updates a pull request named `chore: release X.Y.Z`. It updates `CHANGELOG.md` and the version in `version.txt`, `backend/pom.xml`, `mobile/package.json`, `mobile/package-lock.json` and `mobile/app.json`.
2. The release pull request runs the same checks as any other. Merge it when the version should be published; until then it keeps collecting changes.
3. Merging it creates the `vX.Y.Z` tag and the GitHub release with the same notes.

| Commit | Before 1.0.0 | From 1.0.0 |
|---|---|---|
| `fix:`, `perf:` | Patch | Patch |
| `feat:` | Minor | Minor |
| `feat!:` or `BREAKING CHANGE:` | Minor | Major |
| `docs:`, `test:`, `build:`, `ci:`, `refactor:`, `revert:` | Patch | Patch |
| `chore:`, `style:` | Not listed, no new version | Same |

Releases are marked as prereleases while the project is before 1.0.0; remove `prerelease` from `release-please-config.json` for the first stable one. Never edit the versions by hand: the `Release config` check fails if they disagree.

**The release app.** Pull requests opened with the default `GITHUB_TOKEN` do not run CI, so the release pull request could never be merged. The workflow uses a token from a GitHub App owned by the maintainer instead:

- installed only on this repository, with read and write access to contents, pull requests and issues;
- its client ID is the `RELEASE_APP_CLIENT_ID` variable and its private key the `RELEASE_APP_PRIVATE_KEY` secret, both in the `release` environment, which only accepts `main`, so workflows on other branches cannot read them;
- the token lasts one hour and is revoked when the job ends;
- it is only used by the `Release` workflow, which runs on pushes to `main`, never on pull requests;
- it cannot bypass the protection of `main`, and cannot merge into it: only the owner can update `main`.

Rotate the key once a year, and at once if it may have leaked: generate a new one in the app settings, update the secret, then delete the old key.

## Protection of `main`

| Rule | Setting |
|---|---|
| Pull request | Required |
| Approvals | 0 required |
| CI checks | Required |
| Conversations | Must be resolved |
| Direct pushes, force pushes and deletion | Blocked, with no bypass |
| Who can update `main` | Only repository admins, that is the owner, through a pull request. A second ruleset, so bots and apps with write access cannot merge |
| Release tags `v*` | Cannot be moved or deleted, except by the owner |

**Why 0 approvals:** one person maintains this project, and GitHub does not let authors approve their own pull requests. Requiring an approval would block every merge. CI, the agent reviews and the owner's decision to merge take its place. If another maintainer joins, require one approval.

Agent reviews are comments, not GitHub approvals. Only CI and unresolved conversations block a merge automatically.

## Deployment

Render builds `backend/Dockerfile` and deploys `main` after CI passes; the database is on Neon. The service address is not published in the repository.

**Startup.** The free plan has 0.1 CPU and 512 MB, and the service sleeps after 15 minutes without requests. To wake up faster, the image:

- records a Java AOT cache while it is built, by starting the app once against a throwaway PostgreSQL. The training stage uses the same image as `docker-compose.yml`, which `DockerImagesTests` checks;
- runs with the serial collector, the C1 compiler only and a fixed 256 MB heap. The cache only works with the same options it was recorded with, and a heap set as a percentage would follow the host's memory on Render, which is much larger than the 512 MB limit, and disable the cache.

`scripts/smoke-test.sh` fails if the JVM cannot use the cache, instead of letting it start slowly without it.

**Database roles.** Flyway connects as the owner of the database; the application connects as a role that can only read and write data. `afterMigrate.sql` grants that role, named by `DB_USERNAME`, the right to connect, which Neon removes from new databases, and access to every table after each migration, except the migration history. The start fails if that role does not exist or its name is not a plain identifier, instead of running without the grants. Spring Modulith's own schema creation is off, so Flyway is the only one that changes the schema. Locally and in CI both are the same role.

| Render variable | Value |
|---|---|
| `DB_URL` | JDBC address of the Neon database, with `sslmode=require&channelBinding=require` |
| `DB_USERNAME`, `DB_PASSWORD` | The application role, with data access only |
| `SPRING_FLYWAY_USER`, `SPRING_FLYWAY_PASSWORD` | The role that owns the database and runs the migrations |

Create the application role with SQL, not in the Neon Console: roles created in the console or API join `neon_superuser`. Leave the password out of the statement and generate it with **Reset password** in the console, so it is not kept in the SQL history. The migration role must not belong to `neon_superuser` either.

The migration password is still in the environment of the running app, because Flyway runs at startup. The separation protects against bugs and SQL injection through the application connection, not against someone who can run code in the process: they would get the migration role, which owns only this database.

## Secrets and real data

This repository is public. Never commit tokens, bank statements, screenshots or real notifications. Use invented examples.

Install [gitleaks](https://github.com/gitleaks/gitleaks) 8.30.1 and enable the hook once per clone:

```bash
git config core.hooksPath .githooks
```

The hook scans history before each push, and CI scans it again. If a secret is ever pushed, revoke it first: deleting the commit is not enough.
