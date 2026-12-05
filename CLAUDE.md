# Recipes

Full-stack recipe manager with AI-assisted import from URLs and photos.

- **Backend:** Spring Boot 3.3.5, Java 21, Gradle, PostgreSQL 16, Flyway, Spring Security (Auth0 JWT resource server)
- **Frontend:** React 19, TypeScript (strict), Vite 7, Tailwind CSS 4, Vitest, Axios, Auth0 React SDK
- **AI import:** Anthropic Messages API (Haiku for text extraction, Sonnet for vision)
- **Production:** Docker Compose: Caddy (TLS + static SPA) → Spring Boot → Postgres

---

## Commands: start here

`make` is the single entry point. Run `make help` for the current list.

| Command | What it does | Needs Docker |
|---|---|---|
| `make doctor` | Checks Java 21, Node (^20.19 or >=22.12), npm, `node_modules`, Docker daemon. Docker down is a warning only. | No |
| `make check` | Frontend lint, type check, unit tests, production-bundle check (no dev-auth code); backend compile and every test that needs no database. Runs all steps, then fails if any failed. | No |
| `make check-frontend` / `make check-backend` | One side of `make check`. | No |
| `make test` | Every test: frontend (unit + bundle check), backend non-DB, and DB-backed against a throwaway Testcontainers Postgres. Never touches the dev database. Stops with a clear message if Docker is down. | Yes |

Output: one PASS/FAIL line per step in the terminal; the full log of each step is in
`build/logs/<step>.log`. On failure the last 30 lines of the log are printed. Read the log before guessing.

`make check` installs frontend dependencies (`npm ci`) when `recipe-ui/package-lock.json` is newer than
`node_modules`.

### Verify loop

1. `make doctor` once per session.
2. `make check` (and `make test` when Docker is running) before changing anything, to confirm a green start.
3. Make the change, with tests.
4. `make check` and `make test` again; fix until green. Show the output.
5. If you added a command or convention, update this file.

### Lower-level commands

Use these only when `make` has no target for what you need.

```bash
./gradlew test                     # backend tests without a database or Docker (what make check runs)
./gradlew integrationTest          # @PostgresTest classes against a Testcontainers Postgres (needs Docker)
./gradlew bootRun                  # backend on :8080; Spring Boot Docker Compose support starts compose.yaml
cd recipe-ui && npm run dev        # frontend on :5173, proxies /api/* to :8080
cd recipe-ui && npm test           # Vitest, single run
cd recipe-ui && npm run test:watch # Vitest, watch mode: never run this unattended, it doesn't exit
cd recipe-ui && npm run lint       # ESLint
cd recipe-ui && npm run typecheck  # tsc -b
cd recipe-ui && npm run build      # type check + production bundle
```

DB-backed tests never use the dev database: they get their own Postgres container (see Testing).

---

## Local setup

- Java 21, Node 20.19+ / 22.12+, Docker.
- Postgres: `docker compose up` (`compose.yaml`; `localhost:5432`, db `mydatabase`, user `myuser`, password `secret`).
  `./gradlew bootRun` also starts it via Spring Boot Docker Compose support.
- Auth0 config, both gitignored:
  - `application-local.yaml` in the repo root (imported by `application.yaml`): JWT `issuer-uri` and `audiences`.
  - `recipe-ui/.env.local`: `VITE_AUTH0_DOMAIN`, `VITE_AUTH0_CLIENT_ID`, `VITE_AUTH0_AUDIENCE`.
- AI import needs `ANTHROPIC_API_KEY`; without it import calls fail. Every call costs money.
- Without Auth0 (dev login bypass, no Auth0 config needed): run the backend with the `dev` profile and the UI with
  `VITE_AUTH_MODE=dev`. The UI then opens straight on the recipe list as "Dev User".
  ```bash
  SPRING_PROFILES_ACTIVE=dev ./gradlew bootRun
  cd recipe-ui && VITE_AUTH_MODE=dev npm run dev
  curl -H 'Authorization: Bearer dev-token' localhost:8080/api/v1/unit/   # API as the dev user
  ```
  Without the profile and flag, Auth0 login is required as before.

---

## Project structure

```
recipes/
├── Makefile                       # entry point: help, doctor, check
├── scripts/harness/               # step.sh (logging step runner), doctor.sh
├── scripts/initWithTestData.sql   # manual sample data, not wired in, may be stale
├── src/main/java/com/maxgarfinkel/recipes/
│   ├── SecurityConfig.java        # every request needs a JWT; stateless; adds UserSyncFilter
│   ├── UserSyncFilter.java        # creates/updates app_user from the JWT sub + name
│   ├── ControllerAdvice.java      # global exception → HTTP mapping (ItemNotFound → 404)
│   ├── LocalCorsConfig.java       # permissive CORS, only under the `local` profile
│   ├── devauth/                   # dev login bypass (dev/e2e profiles) and its startup guard
│   ├── PageResponse.java          # paged response wrapper
│   ├── recipe/                    # recipes and their ingredient quantities
│   │   └── importing/             # URL/photo import pipeline (see below)
│   ├── ingredient/                # ingredients and ingredient aliases
│   ├── unit/                      # units of measurement (read-only)
│   └── user/                      # AppUser, synced from Auth0
├── src/main/resources/
│   ├── application.yaml           # env-var driven config; imports ./application-local.yaml
│   ├── db/migration/              # Flyway V1–V9
│   ├── prompts/                   # LLM prompts (v3 is live; earlier versions kept)
│   └── schema/                    # JSON schema the LLM output is validated against
├── src/test/java/...              # JUnit 5; DB-backed classes are @PostgresTest (Testcontainers)
├── recipe-ui/src/
│   ├── main.tsx                   # entry point: router + AuthProvider + App
│   ├── App.tsx                    # routes, behind ProtectedRoute
│   ├── api.ts                     # Axios instance (baseURL from VITE_API_BASE)
│   ├── apiHooks.ts                # React hooks for every API call
│   ├── Types.ts                   # hand-written copies of the backend DTOs
│   ├── auth/                      # AppAuth abstraction, Auth0/dev providers, ProtectedRoute, AuthInterceptor
│   ├── context/ToastContext.tsx   # toast notifications
│   ├── hooks/useAsync.ts
│   ├── recipe/                    # list, detail, editor pages
│   │   └── importing/             # import page and preview form
│   ├── Ingredient/                # ingredient search, selector, manage page
│   ├── Unit/                      # immutable unit classes with conversion
│   └── testUtils/                 # deferred() promise helper, Vitest setup
├── compose.yaml                   # local Postgres
├── compose.prod.yaml, Dockerfile, recipe-ui/Dockerfile, Caddyfile, deploy.sh   # production
└── README.md                      # human setup and production deployment guide
```

---

## Architecture

### Backend: feature packages, layered

Each feature package follows `Controller → Service → Repository → JPA entity`, with DTOs at the API boundary.

- **Controller:** maps HTTP requests to service calls. HTTP details don't leak below this layer.
- **Service:** application logic; delegates persistence to repositories.
- **JPA entity:** both domain object and persistence entity.
- **DTO:** the API contract; keeps entities (and their cycles) out of JSON.
- Lombok (`@RequiredArgsConstructor`, `@Getter`, `@Setter`) for boilerplate.

### Data model

- `Recipe` 1→N `IngredientQuantity`; each quantity has its own `Unit` (V6 moved unit from ingredient to quantity).
- `IngredientQuantity` N→1 `Ingredient`.
- `Ingredient` has a `defaultUnit` (a suggestion only). Names are unique, case-insensitive and trimmed (V9).
- `IngredientAlias`: raw ingredient text from an import → ingredient + unit, so later imports resolve it automatically.
- `Unit` optionally references a base unit with a conversion factor.
- `AppUser`: one row per Auth0 `sub`. Recipes aren't owned by a user.

### Recipe import pipeline (`recipe/importing/`)

- **URL:** `UrlFetcher` → `CompositeRecipeExtractor` tries `SchemaOrgExtractor` (schema.org JSON-LD; ingredient
  lines refined by `LlmIngredientRefiner`), then `LlmExtractor` (whole page to the LLM).
- **Photo:** `VisionRecipeExtractor` (vision model).
- LLM output is validated against `schema/recipe-extraction-schema.json`, then `ImportService` resolves units,
  ingredients and aliases. The result is a `RecipeImportDraft` the user edits before saving. Nothing is saved by import.
- `AnthropicClient` makes the HTTP calls; models come from `anthropic.llm-model` / `anthropic.vision-model`.
  Backend tests mock it.

### Auth

- Backend: OAuth2 resource server; every endpoint needs a valid Auth0 JWT (`AUTH0_ISSUER_URI`, `AUTH0_AUDIENCE`).
- Frontend: components use `useAppAuth()` (`auth/AppAuth.ts`), never `useAuth0` directly. `AuthProvider` picks
  `Auth0AuthProvider` or, when built/served with `VITE_AUTH_MODE=dev`, `DevAuthProvider`. `ProtectedRoute` wraps all
  routes; `AuthInterceptor` adds the access token to Axios.
- Dev login bypass: under the `dev` or `e2e` Spring profile, `devauth/DevAuthConfig` registers `DevJwtDecoder`, which
  accepts only the bearer token `dev-token` as `dev-user` ("Dev User") and replaces the Auth0 decoder.
  `DevAuthGuard` (always on) fails startup if that decoder exists without one of those profiles, or with a
  datasource that isn't on localhost.
- Frontend guards: `__DEV_AUTH__` is a build-time constant (`vite.config.ts`), so a normal build drops
  `DevAuthProvider`; `vite build` in production mode with `VITE_AUTH_MODE=dev` fails (use `--mode e2e`);
  `npm run test:bundle` (in `make check`) proves the production bundle has no `dev-token`.
- Tests: `TestConfig` replaces the `JwtDecoder` with one that accepts any token as `test-user`.

### Frontend

- Routes (`main.tsx`), all behind Auth0 login:

  | Path | Page |
  |---|---|
  | `/` | `RecipeMenu`: recipe list |
  | `/recipe/:id` | `RecipePage`: recipe detail |
  | `/new-recipe` | `RecipeEditorPage`: create |
  | `/recipe/:id/edit` | `RecipeEditorPage`: edit |
  | `/import-recipe` | `ImportRecipePage`: import from URL or photo |
  | `/manage-ingredients` | `ManageIngredientsPage`: paged ingredient list; edit name and default unit; view and delete aliases |

- API hooks (`apiHooks.ts`) return `{ data, loading, error, <callback> }`, named `useFetch*` / `useSave*`, with
  `useCallback` handlers.
- `Unit/` classes are immutable (`Object.freeze()`).
- Styling: Tailwind 4 with a custom theme (dark/mid/white palette, Roboto + Slabo). Global styles in `index.css`;
  some component CSS files.
- Recipe method is edited with `@mdxeditor/editor` and rendered with `react-markdown`.

---

## API

All endpoints are under `/api/v1/` and need a bearer token.

| Resource | Endpoints |
|---|---|
| Recipes | `GET /recipe/`, `GET /recipe/{id}`, `POST /recipe/`, `PUT /recipe/{id}`, `DELETE /recipe/{id}` |
| Import | `POST /recipe/import/preview` (JSON `{url}`), `POST /recipe/import/preview/image` (multipart `image`, max 15 MB) |
| Ingredients | `GET /ingredient/`, `GET /ingredient/page`, `POST /ingredient/`, `PUT /ingredient/{id}`, `DELETE /ingredient/{id}`, `GET /ingredient/{id}/alias` |
| Ingredient aliases | `POST /ingredient-alias/`, `DELETE /ingredient-alias/{id}` |
| Units | `GET /unit/` |

---

## Database migrations (Flyway)

Add a new `V<n>__<Name>.sql`; never edit an applied migration.

| Migration | Change |
|---|---|
| `V1__Ingredient.sql` | `unit` table (19 units: g, kg, oz, ml, tbsp, …) and `ingredient` |
| `V2__Recipe.sql` | `recipe` and `ingredient_quantity` |
| `V3__Recipe_servings.sql` | `recipe.servings` |
| `V4__Recipe_source_url.sql` | `recipe.source_url` |
| `V5__Length_units.sql` | length units: cm, mm, m, in |
| `V6__IngredientQuantity_unit.sql` | `ingredient.unit` → `default_unit`; `ingredient_quantity.unit_id`, backfilled |
| `V7__IngredientAlias.sql` | `ingredient_alias` |
| `V8__User.sql` | `app_user` |
| `V9__Ingredient_unique_name.sql` | merges duplicate ingredients; unique case-insensitive trimmed names |

---

## Testing

### Backend (JUnit 5, AssertJ, Mockito)

- Classes that need Postgres are annotated `@PostgresTest`: `SpringTestBase` subclasses (full `@SpringBootTest`
  on a random port), `RecipeJPATest`, `RecipesApplicationTests`, `TestDatabaseIsolationTest`. The annotation
  tags the class `db` (so only `integrationTest` runs it) and points the datasource at `TestDatabase`: one
  Testcontainers Postgres per test JVM, image pinned to the production one (`TestDatabaseImageTest` checks it
  against `compose.prod.yaml`).
- Every Gradle test JVM gets an unresolvable `spring.datasource.url`, so a DB test missing `@PostgresTest`
  fails with `UnknownHostException: use-PostgresTest-annotation.invalid` instead of reaching a real database.
- `./gradlew test` runs everything else: `@WebMvcTest` controller tests and plain unit tests.
- `DatabaseCleaner.clean(jdbcTemplate)` (called before each test by `SpringTestBase` and `RecipeJPATest`)
  truncates every public table and restarts every sequence, read from the catalog: new tables need no change.
  It keeps `flyway_schema_history` and `unit` (seeded by migrations); add a table to `REFERENCE_TABLES` if a new
  migration seeds data the app needs.
- Testcontainers is pinned to 1.21.4 in `build.gradle`: the version Spring Boot 3.3.5 manages can't talk to
  Docker Engine 29+.

### Frontend (Vitest, jsdom, React Testing Library)

- Axios is mocked in hook tests. `App.test.tsx` instead swaps the real Axios instance's adapter, to check the
  bearer token each auth provider sends.
- No automatic cleanup between tests (Vitest globals are off): call `cleanup()` in `afterEach` when a file renders
  more than once.
- `testUtils/deferred.ts` gives controllable promises for loading/error states.

### Lint baseline

`recipe-ui/eslint-suppressions.json` records existing ESLint errors (ESLint bulk suppressions) so lint stays green.
Don't add to it: fix new errors. When you fix a suppressed one, run `npx eslint . --prune-suppressions` in
`recipe-ui/`.

---

## Key configuration files

| File | Purpose |
|---|---|
| `Makefile` | Entry point targets |
| `build.gradle` | Spring Boot 3.3.5, dependencies, `test` / `integrationTest` split, datasource guard |
| `src/main/resources/application.yaml` | Datasource, Auth0, Anthropic, upload limits (env vars with local defaults) |
| `recipe-ui/vite.config.ts` | React + Tailwind plugins, `/api` proxy, Vitest config |
| `recipe-ui/eslint.config.js` | ESLint: TypeScript, React Hooks, React Refresh; ignores `dist/`, `coverage/` |
| `recipe-ui/tsconfig.app.json` | Strict TypeScript, no unused locals/parameters |
| `compose.yaml` / `compose.prod.yaml` | Local Postgres / production stack |
| `.env.example` | Production environment variables |
