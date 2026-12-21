# CLAUDE.md

Instructions for Claude Code and every developer working in this repository. The design lives in the LLD (sections referenced below); this file is the short version.

## Build and run

- Everything: `./mvnw verify` (Java 21; Maven is downloaded by the wrapper)
- New service: write its contracts first, then `bin/new-service <context> [--redis]` (archetype from profile-service, LLD 11)
- One service: `./mvnw -pl services/<service> quarkus:dev` (PostgreSQL, RabbitMQ, Keycloak and Redis start through Dev Services)
- Contract checks: `cd tooling/contract-checks && npm ci && npm run lint:openapi && npm run validate:asyncapi`, then `python3 tooling/contract-bootstrap/check.py .`

## Layout

- `bom/` is the parent POM and BOM: Quarkus 3.40 LTS and every version are pinned there only.
- `libs/platform-*` are the shared libraries; `libs/platform-service-starter` bundles them with the core extensions.
- `services/<service>/` holds one service: `contracts/` (openapi.yaml, asyncapi.yaml, errors.yaml) and, once created, its Maven module.
- `deploy/<deployment>/` groups service modules into one application, for example `core-app`; its tests prove the modules stay apart.
- `contracts/common/` holds shared error codes, shared OpenAPI components, the CloudEvents envelope and the Spectral ruleset.

## Rules

- **Layers:** api -> application -> domain; infrastructure implements the ports in application. The domain has no framework types. Never import another service's code; use its contract (generated REST client or events). `PlatformArchitectureRules` in platform-test checks this (LLD 1, 17).
- **Contracts first:** change openapi.yaml or asyncapi.yaml, run the generators, then implement. Never edit generated code. A breaking change needs the architect's approval and a new API version (LLD 2).
- **Protection:** implement each operation's `x-protection` with `CurrentCaller` (requireOrgRole, requireRole, requireSelf) and `@RequiresAuthLevel` for `stepUp: true` (LLD 4, 5).
- **Errors:** throw `PlatformException` through `Errors.*` with a code from the service's errors.yaml or the shared one; add the English title to `src/main/resources/messages/<context>-errors_en.properties` under the code's messageKey. Never build error responses by hand (LLD 9).
- **Events:** publish only through `Outbox.publish(...)` inside the use case's transaction. Inject both with the module's qualifier, `@PlatformModule("project") Outbox outbox`. Consumers read with `Inbox.read(...)` and handle inside `Inbox.handleOnce(...)` so redeliveries are skipped (LLD 6).
- **Configuration:** every service sets `platform.context` (for example `project`); limits and periods are configuration with the defaults of LLD section 23 (D40), never constants in code.
- **Grouped deployment (D37):** service modules share a process, so everything a module owns carries its context: datasource, persistence unit, Flyway location `db/migration/<context>`, channels `<context>-...-events`, message bundle, configuration keys and cache names. `deploy/*` modules add configuration only, never code, and modules never call each other in-process.
- **Caches:** every cache has an expiry and a maximum size in configuration; start-up fails otherwise (LLD 13). A `@CacheResult` method that reads the database uses `@Transactional(REQUIRES_NEW)`, because it may run on another thread than its caller.
- **Languages:** English only at launch (D38). All user-facing text goes through message bundles; layouts stay right-to-left ready.
- **Tests:** every use case has unit tests, every endpoint a contract test, every consumer a replay test.

## Working with Claude Code (LLD 22)

- One task = one pull request of one kind: contract, implementation, tests, or build and configuration.
- Work on a branch; a developer reviews every pull request before it is merged. Never push to main.
- Out of scope: production systems, secrets, Terraform, Helm values for production, Argo CD, Keycloak realm exports.
- Ask the architect before breaking a contract, adding a dependency, or changing security-sensitive code (authentication, authorisation, step-up, reward codes, identity checks).
