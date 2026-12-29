# repo-integration-service

Created from the platform service archetype (LLD 11). The specification is LLD section 23; the rules are in the
repository's CLAUDE.md.

| Where | What |
| --- | --- |
| `contracts/` | openapi.yaml, asyncapi.yaml, errors.yaml: the source of truth; change them first |
| `src/main/java/.../api` | Resources implementing the generated interfaces, and mappers |
| `src/main/java/.../application` | Use cases and their ports |
| `src/main/java/.../domain` | Plain Java domain |
| `src/main/java/.../infrastructure` | Persistence, messaging, clients |
| `src/main/resources/db/migration/repo` | Flyway migrations in schema `repo` |
| `src/main/resources/messages/repo-errors_en.properties` | English error titles, keyed by errors.yaml messageKey |

profile-service is the worked example for every pattern: ETags and If-Match, idempotency keys, outbox events,
inbox consumers, organisation-role checks, step-up, cursor paging.

```
./mvnw -pl services/repo-integration-service quarkus:dev
```

## Dev mode with a sandbox GitHub App

Each developer uses their own sandbox GitHub App (decided 2026-12-29). Never use the production App, and never
commit its key or secrets.

1. Create a GitHub App under your own account (Settings, Developer settings, GitHub Apps):
   - Repository permissions, all read-only: Metadata, Contents, Pull requests, Issues.
   - Subscribe to events: Installation, Installation repositories, Pull request, Pull request review.
   - Webhook URL: a tunnel to `http://localhost:8080/webhooks/github` (for example smee.io), and a webhook secret of
     at least 16 characters.
2. Generate a private key (a `.pem` file) and install the App on a test repository.
3. Start dev mode with the App's values in the environment:

```
export GITHUB_APP_ID=<the App ID>
export GITHUB_APP_PRIVATE_KEY="$(cat ~/path/to/sandbox-app.private-key.pem)"
export GITHUB_WEBHOOK_SECRET=<the webhook secret>
./mvnw -pl services/repo-integration-service quarkus:dev
```

Without these variables dev mode still starts. Webhooks are checked against a fixed dev secret, and every call to
GitHub fails with a clear error.

