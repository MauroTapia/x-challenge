# Quickstart — validate 003-tweets

```bash
cd backend && ./mvnw verify     # Docker running, for Testcontainers
```

Expected green: `CreateTweetIT`, `GetTweetIT`, `DeleteTweetIT`, `UserTweetsIT`, `CreateTweetRequestTest`, `TweetTest`,
`TweetCommandServiceTest`, `CursorCodecTest`, `ArchitectureTest`, `TableOwnershipTest`; coverage ≥ 85 %.

## By hand

With the stack up (`cp .env.example .env && docker compose up -d --build`), register two users as in the 001-auth
quickstart and keep their access tokens in `$ADA` and `$GRACE`.

```bash
API=http://localhost:8080/api/v1
curl -si -H "Authorization: Bearer $ADA" -H 'Content-Type: application/json' -d '{"content":" hola "}' $API/tweets
                                                                       # 201, Location, content "hola"
curl -si $API/tweets/$ID                                               # 200, anonymous
curl -si -X DELETE -H "Authorization: Bearer $GRACE" $API/tweets/$ID   # 403
curl -si -X DELETE -H "Authorization: Bearer $ADA" $API/tweets/$ID     # 204, also the second time
curl -si $API/tweets/$ID                                               # 404
curl -s "$API/users/ADA_L/tweets?limit=2"                              # items + nextCursor
curl -si "$API/users/ada_l/tweets?limit=51"                            # 400
```
