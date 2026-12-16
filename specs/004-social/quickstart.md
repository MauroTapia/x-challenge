# Quickstart — 004-social

Prerequisites: Java 21 and Docker running.

1. `cd backend && ./mvnw verify` → green: unit, ITs, ArchUnit, table ownership, coverage ≥ 85 %, Spotless.
2. Only this module: `./mvnw verify -Dit.test='Follow*IT,Like*IT' -Dtest='Follow*Test,Like*Test' -Djacoco.skip=true`.

| Scenario (spec.md) | Proof |
|---|---|
| US1 1–8 | `FollowIT` |
| US2 1–8 | `LikeIT` |
| US3 1–9 | `FollowListIT` |
| Indexes (D7) | `FollowSchemaIT` |
| Fails closed without a viewer (FR-007) | `FollowControllerTest`, `LikeControllerTest` |
