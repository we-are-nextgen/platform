# Contract bootstrap

Wrote version 1.0.0 of the wave 1 contracts from LLD section 23 so that names, error codes and event types are consistent.

- `services.py`: the section 23 data (operations, protection, schemas, events, error codes)
- `dsl.py`: the compact field notation used in `services.py`
- `build.py`: writes `openapi.yaml`, `asyncapi.yaml` and `errors.yaml` (`python3 build.py <dir>`)
- `check.py`: cross-checks error codes and event wiring across all contract files; keep it in CI

The YAML files are now the source of truth. Do not regenerate over edited files.
