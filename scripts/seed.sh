#!/usr/bin/env bash
# Loads the demo data of scripts/seed.sql into the database of docker-compose.yml. Safe to run again.
# Needs the db service up and the backend started: its migrations create the tables.
set -euo pipefail

cd "$(dirname "$0")/.."

WAIT_SECONDS=60

if [ -z "$(docker compose ps --status running -q db)" ]; then
  echo "seed: the db service is not running. Start it with: docker compose up -d --build" >&2
  exit 1
fi

# Inside the container, with its own user and database: no local psql and no credentials needed.
run_psql() {
  docker compose exec -T db sh -c 'exec psql -U "$POSTGRES_USER" -d "$POSTGRES_DB" -X -q -v ON_ERROR_STOP=1 "$@"' psql "$@"
}

tables_exist() {
  [ "$(run_psql -tAc "SELECT to_regclass('public.likes') IS NOT NULL" </dev/null 2>/dev/null)" = "t" ]
}

deadline=$((SECONDS + WAIT_SECONDS))
until tables_exist; do
  if [ "$SECONDS" -ge "$deadline" ]; then
    echo "seed: no tables after ${WAIT_SECONDS} s. The backend creates them when it starts: is it running?" >&2
    exit 1
  fi
  sleep 1
done

run_psql --single-transaction -f - < scripts/seed.sql

echo "Seed loaded. Sign in with ana_dev@example.com / demo1234 (every demo user has the same password)."
