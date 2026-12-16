# Contract: seed command

HTTP: no change. `getTimeline` in `contracts/openapi.yaml` is implemented as written.

| | |
|---|---|
| Command | `./scripts/seed.sh`, from any directory |
| Needs | the compose `db` service up, and the backend started at least once or starting (it creates the tables) |
| Target | only the `db` service of this repo's `docker-compose.yml` |
| Waits | up to 60 s for the tables to exist |
| Success | exit 0; prints the demo credentials |
| Failure | exit ≠ 0 with a message on stderr; nothing is loaded (one transaction) |
| Repeat | safe: existing rows are never changed or removed |
