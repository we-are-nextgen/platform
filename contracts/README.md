# Wave 1 contract files

Contract-first sources for the six core-loop services, written from LLD section 23 (wave 1 service specifications). Version 1.0.0, 8 December 2026.

## Layout

```
(repository root)
  contracts/
    README.md                     this file
    common/
      .spectral.yaml              lint ruleset (Spectral OAS recommended + house rules)
      errors.yaml                 shared error codes (LLD 23.8)
      openapi-common.yaml         shared OpenAPI components (Problem, paging, headers, security)
      cloudevents-envelope.yaml   CloudEvents 1.0 envelope used by every event
  services/<service>/contracts/
    openapi.yaml                  REST contract, OpenAPI 3.1
    asyncapi.yaml                 events published and consumed, AsyncAPI 3.0
    errors.yaml                   the service's own error codes
  tooling/contract-bootstrap/     the script that produced the first version (see below)
```

| Service | Operations | Service error codes | Publishes | Consumes |
| --- | --- | --- | --- | --- |
| profile-service | 28 | 15 | 11 | 4 |
| project-service | 26 | 13 | 7 | 9 |
| contribution-service | 15 | 14 | 10 | 15 |
| skill-service | 17 | 6 | 4 | 6 |
| repo-integration-service | 9 | 8 | 4 | 5 |
| reward-service | 14 | 9 | 10 | 10 |

## Conventions in the files

**OpenAPI**

- Every operation has an `operationId` (used for generated method names) and an `x-protection` object: `level` (public, signed-in, contributor, org-role, project-role, staff, service, webhook), `roles`, `ownership: true` when code must also check that the caller owns the record, and `stepUp: true` when the token needs the step-up `acr`.
- Security: one `keycloak` OpenID Connect scheme. Public operations accept an optional token (`security: [{}, {keycloak: []}]`) so members can see more; the webhook has none and is protected by its HMAC signature.
- Errors: every error response is `application/problem+json` with the `Problem` schema and lists its codes in `x-error-codes`. Each code is in the service's `errors.yaml` or in `common/errors.yaml`.
- Updates that change an aggregate take `If-Match` (412 or 428); reads of single aggregates return `ETag`. Creates that a client may retry take a required `Idempotency-Key`.
- Tags follow the top-level resource (`Me`, `Organisations`, `Contact requests`, ...; `Internal` and `Webhooks` for those roots). The server generator makes one interface per tag at the tag's common path, and Quarkus REST picks the most specific class path first, so a tag must never cover another tag's routes. `check.py` enforces this.
- No `readOnly` properties and no `maxLength` on `format: uri`: the generator drops setters for read-only properties and puts `@Size` on `java.net.URI`, which bean validation cannot check. Requests use their own `*Create`/`*Update` schemas instead.
- Lists return `{items, nextCursor}` and take `cursor` and `limit` (1 to 100, default 20).
- `POST /api/v1/rewards/{rewardId}/claim` returns `Cache-Control: no-store`; code values appear nowhere else.

**AsyncAPI**

- One channel per event. The address is the routing key, which is also the CloudEvents `type`: `platform.<context>.<event>.v1`, for example `platform.contribution.attested.v1`.
- Published channels bind to the topic exchange `platform.<context>`. Consumed channels bind to the quorum queue `<consumer>.<source context>` and list its retry queues (`.retry.10s`, `.retry.1m`, `.retry.10m`) and dead letter queue (`.dlq`), as in LLD 6.
- Each message payload is the CloudEvents envelope with `type` and `source` fixed and `data` set to `<Event>Data`.
- Consumers carry a copy of each consumed event's schema. The publisher's file is the source; the contract check fails when copies drift.

**errors.yaml**

`code`, `status`, `title` (English default) and `messageKey` (`errors.<context>.<code in lower case>`) for each code. Translations go into the message catalogue (LLD 10); English only at launch (D38).

## Placeholders to replace

- `https://api.example.org`, `https://auth.example.org/...`, `rabbitmq.example.org`: real hosts once the platform's domain and the provider (D26) are chosen.
- `https://errors.example.org/` is the problem `type` base (LLD 23.8 open point).

## Events from services that have no contract yet

These are consumed by wave 1 services. Their payloads are defined in the consumers' files and move to the owner's `asyncapi.yaml` when that contract is written:

- trust-safety-service: OrganisationVetted, SanctionApplied, SanctionLifted, DisputeResolved, CaseResolved, IdentityCheckPassed, IdentityCheckFailed
- achievement-service: StageCompleted, BadgeAwarded
- learning-lab-service: DomainPublished (new; to be added to LLD section 19)

## Checks run on this version

CI runs the lint, AsyncAPI, cross-check and oasdiff steps on every pull request (`.github/workflows/contracts.yml`).

| Check | Tool | Result |
| --- | --- | --- |
| OpenAPI 3.1 validity | openapi-spec-validator | 6 of 6 valid |
| AsyncAPI 3.0 validity | @asyncapi/parser | 6 of 6 valid, no warnings |
| Lint | Spectral with `common/.spectral.yaml` | no errors, no warnings |
| Error codes | `check.py` | every code returned is registered, every registered code is returned, statuses match |
| Event wiring | `check.py` | every consumed event is published by a wave 1 contract or listed above; every copy of an event's schema equals its source |
| Front-end generation | Orval (fetch client) + `tsc --strict` | 6 of 6 generated and compiled |

Not yet run: the Quarkiverse server and client generators. They run when profile-service, the reference service, is added.

## From now on

The YAML files are the source of truth. Edit them directly, in a pull request reviewed by a developer; breaking changes need the architect (LLD 22). `oasdiff` in CI flags breaking OpenAPI changes.

The bootstrap script in `tooling/contract-bootstrap` was only used to write version 1.0.0 consistently from LLD section 23. Do not regenerate over edited files. Its `check.py` stays useful as a CI step:

```
python3 tooling/contract-bootstrap/check.py .
```
