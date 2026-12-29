# reward-service

Created from the platform service archetype (LLD 11). The specification is LLD section 23; the rules are in the
repository's CLAUDE.md.

| Where | What |
| --- | --- |
| `contracts/` | openapi.yaml, asyncapi.yaml, errors.yaml: the source of truth; change them first |
| `src/main/java/.../api` | Resources implementing the generated interfaces, and mappers |
| `src/main/java/.../application` | Use cases and their ports |
| `src/main/java/.../domain` | Plain Java domain |
| `src/main/java/.../infrastructure` | Persistence, messaging, clients |
| `src/main/resources/db/migration/reward` | Flyway migrations in schema `reward` |
| `src/main/resources/messages/reward-errors_en.properties` | English error titles, keyed by errors.yaml messageKey |

profile-service is the worked example for every pattern: ETags and If-Match, idempotency keys, outbox events,
inbox consumers, organisation-role checks, step-up, cursor paging.

```
./mvnw -pl services/reward-service quarkus:dev
```

## Reward codes

Codes are stored encrypted (decided on #45): each code has its own AES-256-GCM data key, wrapped by a
key-encryption key. Start-up fails without that key.

| Variable | Meaning |
| --- | --- |
| `REWARD_CODE_KEK` | The key-encryption key: base64 of 32 random bytes, for example `openssl rand -base64 32` |
| `REWARD_CODE_KEK_ID` | Its name, stored with every code (default `kek-1`) |
| `REWARD_CODE_PREVIOUS_KEKS` | After a rotation: earlier keys that must still open stored codes, `id=base64,id=base64` |

Dev mode and tests use a fixed key from `application.properties`; it is public and must never be used elsewhere.
A Vault-backed key provider will replace the environment variable later; stored codes keep their format.

A code is decrypted only in `POST /api/v1/rewards/{id}/claim`, after step-up, and is never logged or cached.
