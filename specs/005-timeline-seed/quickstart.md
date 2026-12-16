# Quickstart: validate 005-timeline-seed

## Automated

```bash
cd backend && ./mvnw verify
```

## By hand

```bash
cp .env.example .env
docker compose up -d --build
./scripts/seed.sh
./scripts/seed.sh      # again: same data

TOKEN=$(curl -s localhost:8080/api/v1/auth/login -H 'Content-Type: application/json' \
  -d '{"email":"ana_dev@example.com","password":"demo1234"}' | sed 's/.*"accessToken":"\([^"]*\)".*/\1/')
curl -s "localhost:8080/api/v1/timeline?limit=2" -H "Authorization: Bearer $TOKEN"
curl -s -o /dev/null -w '%{http_code}\n' localhost:8080/api/v1/timeline      # 401
```

Expected: two tweets, newest first, with `author`, `likeCount` and `likedByMe`, and a `nextCursor` that returns the
following two when sent as `&cursor=`. See [contracts/seed-command.md](./contracts/seed-command.md).
