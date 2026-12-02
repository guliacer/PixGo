# ADR-0002: Package Room Migration Schemas for Instrumented Tests

> Historical note (2026-12-02): the migration test source was removed under the user-directed test cleanup. Migration assets and schema history remain; future schema changes require the upgrade verification described in AGENTS.md R28.


## Status
Implemented (2026-06-22)

## Context
`MigrationTest` verifies upgrades from database versions 5, 8, and 9 to the current version 10, but only `10.json` was present under `app/schemas`. Android instrumented tests also did not package `app/schemas` as test assets, so `MigrationTestHelper` could not create historical databases.

After adding the missing assets, the tests exposed a real migration gap: version 10 contains the current transfer task columns and support tables, while the `9 -> 10` migration was a no-op.

## Decision
Package `app/schemas` into `androidTest` assets, add historical schema files for versions 5, 8, and 9, and make `DatabaseModule.allMigrations()` the single migration list used by both production database creation and migration tests.

The `9 -> 10` migration now rebuilds `imported_files` and `transfer_tasks` into the current schema while preserving known legacy data, then creates version 10 support tables if they do not exist.

## Consequences
- Full `connectedDebugAndroidTest` can validate Room migrations end to end.
- Historical migration tests now fail if a future schema change forgets a migration or schema export.
- The fix does not change the current Room database version or entity model.

## Alternatives Considered
1. Disable or narrow `MigrationTest` - rejected because it would hide migration regressions.
2. Use destructive migration for tests - rejected because PixGo must protect user transfer history.
3. Copy only `10.json` into test assets - rejected because historical database creation still requires version-specific schemas.
