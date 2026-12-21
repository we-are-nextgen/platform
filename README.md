# NextGen platform

Back end of the Global Open Technology Ecosystem (working name NextGen): Quarkus microservices with contract-first APIs and events. The design is in the Specification, the Solution Design and the Low-Level Design (LLD); this repository follows LLD sections 11 (Quarkus reference design), 22 (delivery) and 23 (wave 1 services).

## What is here

| Path | Contents |
| --- | --- |
| `bom/` | Parent POM and BOM: Quarkus 3.40.2 LTS, Java 21, MapStruct, ArchUnit, plugin settings |
| `libs/platform-i18n` | Request language from Accept-Language, supported locales, message lookup (LLD 10) |
| `libs/platform-errors` | `PlatformException`, `Errors` factory, RFC 9457 problem details mappers (LLD 9) |
| `libs/platform-security` | `PlatformIdentityAugmentor`, `CurrentCaller`, organisation roles, step-up with `@RequiresAuthLevel` (LLD 4, 5) |
| `libs/platform-events` | CloudEvents envelope, transactional `Outbox` and `OutboxRelay`, idempotent `Inbox`, outbox and inbox tables (LLD 6) |
| `libs/platform-cache` | Start-up check that every cache has expiry and size, invalidation helper (LLD 13) |
| `libs/platform-test` | Architecture rules and test helpers (LLD 11, 17) |
| `libs/platform-service-starter` | POM-only bundle of the core extensions and platform libraries |
| `contracts/` | Shared error codes, OpenAPI components, CloudEvents envelope, Spectral ruleset, contracts README |
| `services/*/contracts/` | Wave 1 contracts: openapi.yaml, asyncapi.yaml, errors.yaml (LLD 23.9) |
| `deploy/core-app` | The core loop in one deployment (LLD 22, D37): profile and project now, contribution, skill and repo-integration when they exist |
| `tooling/platform-service-archetype` | Template for new services, made from profile-service; its integration test generates and builds two sample services |
| `bin/new-service` | Creates a service from the archetype: `bin/new-service project` (add `--redis` for shared caches) |
| `tooling/` | Also the contract bootstrap script and cross-check, and the contract lint and validation tools |

Services are added one at a time (LLD 22, wave 1): profile-service is the reference service and the worked example of every pattern; the others (project, contribution, skill, repo-integration, reward) are created with `bin/new-service` once their contracts are in place.

## Getting started

```
./mvnw verify
```

Needs Java 21. The wrapper downloads Maven 3.9.16 on first use (set `MVNW_REPOURL` to use a mirror).

## A service's settings

| Key | Example | Meaning |
| --- | --- | --- |
| `platform.context` | `project` | Contexts whose error titles are looked up, `errors.project.*` in `messages/project-errors_en.properties`; a grouped deployment lists all its modules |
| `PROJECT_DB_USER`, `PROJECT_DB_PASSWORD` | | Optional database user per module; without them every module uses `DB_USER` and `DB_PASSWORD` |
| `platform.i18n.supported-locales` | `en` | Supported languages (English only at launch, D38) |
| `platform.errors.type-base` | `https://errors.example.org/` | Base of the problem `type` URL; replaced when the domain is chosen |
| `platform.events.relay-interval` | `0.5s` | How often the outbox relay runs |
| `platform.cache.check` | `fail` | `warn` only logs missing cache settings (local development) |

## Contributing

See `CLAUDE.md` for the rules every change follows, and the pull request template for the checks. A developer reviews every pull request; breaking contract changes, new dependencies and security-sensitive code also need the architect.
