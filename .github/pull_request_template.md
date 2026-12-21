## What and why

<!-- One task = one pull request of one kind (LLD 22): contract, implementation, tests, or config. -->

## Kind

- [ ] Contract (openapi.yaml, asyncapi.yaml, errors.yaml)
- [ ] Implementation
- [ ] Tests only
- [ ] Build, CI or configuration

## Checks

- [ ] `./mvnw verify` passes locally
- [ ] Contract changes are backwards compatible, or the architect approved the breaking change
- [ ] New error codes are in errors.yaml and in messages/<context>-errors_en.properties
- [ ] Events are published through the outbox only; consumers are idempotent (inbox)
- [ ] No secrets, production values, Terraform or Argo CD changes

## Needs architect approval?

<!-- Breaking contract changes, new dependencies, security-sensitive code (LLD 22). -->
