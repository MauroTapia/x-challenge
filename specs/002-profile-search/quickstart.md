# Quickstart: 002-profile-search

Needs Docker and Java 21.

## Automated

```bash
cd backend && ./mvnw verify                        # everything, coverage and architecture rules
cd backend && ./mvnw test -Dtest='UserProfileIT,OwnProfileIT,UserSearchIT'
```

## By hand

```bash
docker compose up -d db && (cd backend && ./mvnw spring-boot:run)   # other terminal
API=http://localhost:8080/api/v1
TOKEN=$(curl -s $API/auth/register -H 'Content-Type: application/json' \
  -d '{"email":"ada@example.com","password":"correct horse","username":"Ada_L","displayName":"Ada"}' | jq -r .accessToken)

curl -s $API/users/me -H "Authorization: Bearer $TOKEN" | jq        # counts at 0, bio ""
curl -s -X PATCH $API/users/me -H "Authorization: Bearer $TOKEN" \
  -H 'Content-Type: application/json' -d '{"bio":"First programmer"}' | jq .bio
curl -s $API/users/ada_l | jq                                       # public, any case
curl -s "$API/users?q=ad&limit=2" | jq                              # items + nextCursor
curl -s -o /dev/null -w '%{http_code}\n' $API/users/me              # 401
curl -s -X PATCH $API/users/me -H "Authorization: Bearer $TOKEN" \
  -H 'Content-Type: application/json' -d '{}' | jq .status          # 400
```

Follows and tweets stay at 0 until 003-tweets and 004-social are merged; the ITs create those rows with SQL.
