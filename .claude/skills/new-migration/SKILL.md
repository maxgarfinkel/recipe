---
name: new-migration
description: Add a Flyway database migration together with everything that must change with it — the JPA entity, the dev seed, the test database cleaner and the docs — and prove it with make test. Use whenever a change needs a new table, column, index, constraint or data fix in Postgres.
---

# Add a database migration

Hibernate runs with `ddl-auto: validate`: the app and every `@PostgresTest` fail to start if an entity and the
migrated schema disagree. So a migration is never a lone SQL file. Never edit an applied migration (any
`V<n>__*.sql` already on `main`): add a new one.

## 1. Write the migration

```bash
ls src/main/resources/db/migration/          # find the highest V<n>
```

- New file `src/main/resources/db/migration/V<n+1>__<Pascal_or_snake_name>.sql` (two underscores).
- Follow the existing style (see `V8__User.sql`): `BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY`, lower-case
  snake_case names, `NOT NULL` where the entity requires a value, foreign keys declared.
- A column added to a table with rows needs a default or a backfill in the same migration (see
  `V6__IngredientQuantity_unit.sql`). A data fix that could fail on duplicates must handle them first
  (see `V9__Ingredient_unique_name.sql`).

## 2. Change the code with it

- **Entity**: add or change the field in the `@Entity` class. `DECIMAL`/`NUMERIC` mapped to `double` needs
  `@Column(columnDefinition = "numeric")`. Nullable fields: `@org.jspecify.annotations.Nullable` (NullAway).
- **DTO / controller** if the API exposes it, then `make api` and commit `openapi.json` and
  `recipe-ui/src/generated/openapi.ts`.
- **Seed** `scripts/dev/seed.sql`: keep it valid for the new schema (new `NOT NULL` columns, renamed tables;
  add a new table to its `TRUNCATE` line if the seed fills it). `SeedDataTest` applies it to a freshly migrated
  database.
- **Reference data**: if the migration inserts rows the app needs at runtime (like `unit`), add the table to
  `DatabaseCleaner.REFERENCE_TABLES` (`src/test/java/com/maxgarfinkel/recipes/DatabaseCleaner.java`), or tests
  truncate it away. Other new tables need no change there.
- **Tests**: a repository or service test for the new behaviour, `@PostgresTest` if it needs the database.

## 3. Docs

In `CLAUDE.md`: add a row to the migration table ("Database migrations (Flyway)"), update the `V1–V<n>` range in
"Project structure", and the "Data model" section if relationships changed.

## 4. Prove it

```bash
make format && make check   # entity, DTO and API contract compile and pass
make test                   # applies every migration to a fresh Testcontainers Postgres; ddl validate,
                            # SeedDataTest and the DB-backed tests run against it
make reset-db               # only if the dev database should get it now (drops dev data, then re-seeds)
```

If the dev stack (`make up`) is running, its backend applies the migration on the next `make down && make up`.
