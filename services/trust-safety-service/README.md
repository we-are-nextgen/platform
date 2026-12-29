# trust-safety-service

Created from the platform service archetype (LLD 11). The specification is LLD section 23; the rules are in the
repository's CLAUDE.md.

| Where | What |
| --- | --- |
| `contracts/` | openapi.yaml, asyncapi.yaml, errors.yaml: the source of truth; change them first |
| `src/main/java/.../api` | Resources implementing the generated interfaces, and mappers |
| `src/main/java/.../application` | Use cases and their ports |
| `src/main/java/.../domain` | Plain Java domain |
| `src/main/java/.../infrastructure` | Persistence, messaging, clients |
| `src/main/resources/db/migration/trust-safety` | Flyway migrations in schema `trust_safety` |
| `src/main/resources/messages/trust-safety-errors_en.properties` | English error titles, keyed by errors.yaml messageKey |

profile-service is the worked example for every pattern: ETags and If-Match, idempotency keys, outbox events,
inbox consumers, organisation-role checks, step-up, cursor paging.

```
./mvnw -pl services/trust-safety-service quarkus:dev
```

## Wave 1 behaviour (LLD 23.7, contract #52)

- **One queue.** Events open cases: OrganisationRegistered (VETTING), ContributionDisputed (DISPUTE),
  IntegrityFlagRaised (INTEGRITY), RewardProblemReported (REWARD_PROBLEM). Reports open REPORT cases (SCAM,
  HARASSMENT and SAFETY with HIGH priority); appeals APPEAL cases; a review request IDENTITY cases.
- **Resolving** needs step-up and an outcome of the case's kind. It publishes CaseResolved and, by kind,
  OrganisationVetted, DisputeResolved, SanctionLifted (an upheld appeal) or the identity check's result.
  Integrity flags are cleared in contribution-service, not here (decided on #52).
- **Sanctions** are applied within a case and lifted with step-up; expired ones end on `trust-safety.jobs.cron`.
  An appeal is reviewed by a moderator other than the one who applied the sanction. Only PERSON and
  ORGANISATION sanctions can be appealed in wave 1.
- **Identity check** (Solution Design, Identity checks): a linked GitHub account older than
  `trust-safety.identity.minimum-account-age`, not suspended, and the person's adult declaration and terms
  acceptance. Run by the person or on RewardHeld; a failure goes to a moderator only on request.

| Setting | Default |
| --- | --- |
| `trust-safety.identity.minimum-account-age` | `P90D` |
| `trust-safety.identity.retry-after` | `P1D` |
| `trust-safety.reports.daily-limit` | `10` |
| `trust-safety.reports.high-priority` | `SCAM,HARASSMENT,SAFETY` |
| `trust-safety.jobs.cron` / `batch` | `0 5 * * * ?` / `500` |

Calls other services' internal APIs with its client-credentials token: profile-service (`PROFILE_SERVICE_URL`)
for the person context and linked accounts, repo-integration-service (`REPO_INTEGRATION_SERVICE_URL`) for a GitHub
account's public signals.
