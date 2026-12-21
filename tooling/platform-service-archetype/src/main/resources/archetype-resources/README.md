# ${artifactId}

Created from the platform service archetype (LLD 11). The specification is LLD section 23; the rules are in the
repository's CLAUDE.md.

| Where | What |
| --- | --- |
| `contracts/` | openapi.yaml, asyncapi.yaml, errors.yaml: the source of truth; change them first |
| `src/main/java/.../api` | Resources implementing the generated interfaces, and mappers |
| `src/main/java/.../application` | Use cases and their ports |
| `src/main/java/.../domain` | Plain Java domain |
| `src/main/java/.../infrastructure` | Persistence, messaging, clients |
| `src/main/resources/db/migration/${serviceName}` | Flyway migrations in schema `${serviceName.replace('-', '_')}` |
| `src/main/resources/messages/${serviceName}-errors_en.properties` | English error titles, keyed by errors.yaml messageKey |

profile-service is the worked example for every pattern: ETags and If-Match, idempotency keys, outbox events,
inbox consumers, organisation-role checks, step-up, cursor paging.

```
./mvnw -pl services/${artifactId} quarkus:dev
```
