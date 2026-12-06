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
| `make doctor` | Checks Java 21, Node (^20.19, ^22.12 or >=24), npm, `node_modules`, jq (Claude Code hooks), Docker daemon, git hooks. jq, Docker and hooks are warnings only. | No |
| `make hooks` | Installs the git hooks (`lefthook.yml`, see Git hooks) and the pinned tools they use (lefthook, gitleaks, osv-scanner) into `.tools/`. Once per clone; again after a tool version change. | No |
| `make check` | Frontend format check (Prettier), lint (type-aware ESLint), type check, unit tests and their coverage minimum, knip (unused files, exports, dependencies), production-bundle check (no dev-auth code), dependency rules (dependency-cruiser), generated API types up to date; backend format check (Spotless), compile with `-Xlint:all`, Error Prone and NullAway as errors, every test that needs no database (the API contract test included), its coverage minimum, and the ArchUnit rules. Prints the baselined count per rule (ESLint, knip, ArchUnit). Runs all steps, then fails if any failed. | No |
| `make check-frontend` / `make check-backend` | One side of `make check`. | No |
| `make test` | Every test: frontend (unit + bundle check), backend non-DB, ArchUnit, and DB-backed against a throwaway Testcontainers Postgres, then the coverage minimum for all backend tests together. Never touches the dev database. Stops with a clear message if Docker is down. | Yes |
| `make format` | Formats the backend Java sources (`spotlessApply`, palantir-java-format) and the frontend (Prettier). Run it before `make check` after editing code. | No |
| `make api` | Regenerates the API contract after a controller or DTO change: `openapi.json` from the controllers (springdoc), then `recipe-ui/src/generated/openapi.ts` from it (openapi-typescript). Commit both. `make check` fails while either is stale. | No |
| `make lock` | Rewrites `gradle.lockfile` (`./gradlew dependencies --write-locks`). Run it after changing a backend dependency, and commit the lockfile: a dependency missing from it fails resolution (strict locking). | No |
| `make audit` | osv-scanner over `recipe-ui/package-lock.json`, `e2e/package-lock.json` and `gradle.lockfile`: known vulnerabilities, counted per lockfile; fails if there are any (full table: `build/logs/audit.log`). Needs network. Not part of `make check`. | No |
| `make java-warnings` | Compiles with the baselined static-analysis rules switched on as warnings and prints hits per rule (the V3 work list); never fails on them. Full list in `build/logs/java-warnings.log`. | No |
| `make e2e` | Playwright suite (`e2e/tests/`) in headless Chromium against a throwaway stack: fresh Postgres container on :15432 (seeded), backend jar on :18080 (`e2e` profile: dev login, Anthropic stub), `vite build --mode e2e` bundle served by `vite preview` on :14173. Always torn down; runs alongside `make up`. `ARGS=tests/import.spec.ts` (any Playwright args) runs part of it. ~35 s. | Yes |
| `make up` | Starts Postgres (compose), the backend jar (`dev` profile: dev login, Anthropic stub) and the Vite dev server (`VITE_AUTH_MODE=dev`) in the background; waits for `/actuator/health` and the UI; seeds if the database has no recipes; prints the URLs. Idempotent. | Yes |
| `make down` | Stops what `make up` started (UI, backend, Postgres container). Database data is kept. | No |
| `make status` | Postgres / backend / UI: running and healthy? Exits non-zero unless all are up. | No |
| `make logs` | Last lines of `.run/backend.log` and `.run/frontend.log` (`LINES=50`, `SERVICE=backend\|frontend\|postgres`). Never follows. | No |
| `make seed` | Replaces recipes, ingredients, quantities and aliases with `scripts/dev/seed.sql` (one transaction). | Yes |
| `make reset-db` | Drops the dev schema, re-runs the migrations (starts the backend; stops it again if it wasn't running) and seeds. | Yes |

Output: one PASS/FAIL line per step in the terminal; the full log of each step is in
`build/logs/<step>.log`. On failure the last 30 lines of the log are printed. Read the log before guessing.

`make e2e` prints one OK/FAIL line per stack step and Playwright's per-test lines. Stack logs: `.run/e2e/`. On failure:
HTML report `build/e2e/report/` (`npx --prefix e2e playwright show-report build/e2e/report`), and per failed test a
screenshot, trace (`npx --prefix e2e playwright show-trace <trace.zip>`) and page snapshot in `build/e2e/results/`.

The running stack (`make up`) keeps pid and log files in `.run/` (gitignored; outside `build/` so `./gradlew clean`
can't orphan processes). UI `http://localhost:5173`, API `http://localhost:8080/api/v1/` with
`Authorization: Bearer dev-token`. `make up` always points the backend at the compose database, ignoring any `DB_*`
variables in the shell. To get a throwaway database without touching the dev one, prefix the targets with
`COMPOSE_PROJECT_NAME=<other-name>`.

`make check` installs frontend dependencies (`npm ci`) when `recipe-ui/package-lock.json` is newer than
`node_modules`.

### Verify loop

1. `make doctor` once per session (`make hooks` if it warns about the git hooks).
2. `make check` (and `make test` when Docker is running) before changing anything, to confirm a green start.
3. Make the change, with tests.
4. `make check` and `make test` again (and `make e2e` when the change touches the UI, routing, proxy, auth or an API the
   UI calls); fix until green. Show the output.
   Commits and pushes run the git hooks (see Git hooks): never skip them (`--no-verify`, `LEFTHOOK=0`) to get past
   a failure; fix it.
5. For a UI change, look at it: the `verify-ui` skill (`make up`, then the Playwright MCP to walk the flow and take a
   screenshot).
6. If you added a command or convention, update this file.

The Claude Code hooks (see Claude Code harness) format each file as you edit it and run `make check-frontend` /
`make check-backend` when you finish a turn with unchecked changes. They are a safety net, not a substitute for
steps 2–4.

### Definition of done

A change is done when all of these hold, and the final message shows the evidence (the PASS lines, the screenshot
path):

- It does what was asked, and only that; anything else found is reported, not fixed in passing.
- New or changed behaviour has tests at the lowest level that can show it (unit, `@WebMvcTest`, `@PostgresTest`,
  Playwright), and coverage minimums still pass.
- `make check` and `make test` pass; `make e2e` too when the UI, routing, proxy, auth or an API the UI calls changed.
- A UI change was looked at in the browser (`verify-ui`).
- Generated files are current: `make api` after a controller or DTO change, `make lock` after a backend dependency
  change; both committed with the change.
- A schema change follows `new-migration` (entity, seed, cleaner, docs move with it).
- No baseline grew (ESLint suppressions, knip baseline, ArchUnit store, `build.gradle` baseline lists), no check or
  hook was skipped, no coverage minimum lowered.
- CLAUDE.md (and README.md for human-facing setup) describes any new command, convention or file.
- Committed on a branch other than `main`, with the hooks run. Not pushed or deployed unless asked.

### Git hooks (`lefthook.yml`)

Installed by `make hooks` into `.git/hooks/`; they call the lefthook binary in `.tools/` by absolute path.

- pre-commit: `gitleaks` scans the staged changes for secrets (default rules plus `.gitleaks.toml`, which allows only
  the dev login token `dev-token`); Prettier and ESLint run on staged files under `recipe-ui/` and `spotlessApply`
  when Java files are staged. Formatting fixes are re-staged; unstaged changes in the same file stay unstaged. Lint
  errors fail the commit (the ESLint baseline still applies).
- pre-push: `make check`.
- Jobs that need Node run through `scripts/harness/with-node.sh`: when the node on PATH is unsupported (an IDE's git
  often has a different PATH than the terminal), it uses the newest nvm-installed version of the `.nvmrc` major, and
  fails with a clear message if there is none.
- A real secret flagged by gitleaks: remove it from the change. A false positive: add the narrowest allowlist entry to
  `.gitleaks.toml`, with its reason.

Pinned tools: `scripts/harness/tools.sh` downloads lefthook, gitleaks and osv-scanner release binaries into
`.tools/<name>-<version>/` (gitignored) after checking their SHA-256; `scripts/harness/tools.sh <name> [args]` runs
one. To upgrade, change the version and the four checksums there, then `make hooks`.

### Deploying (`deploy.sh`)

`./deploy.sh` (with `VPS_USER`, `VPS_HOST`, `REMOTE_DIR`) refuses a working tree with uncommitted or untracked
changes, runs `make test e2e` and stops if it fails, then `git push` (which runs the pre-push hook) and rebuilds the
stack on the VPS. It deploys whatever the VPS's checkout pulls; it doesn't check the branch. Never run it unless asked.

### Browser checks by hand: Playwright MCP

`.mcp.json` registers a `playwright` MCP server (`scripts/e2e/playwright-mcp.sh`: the `@playwright/mcp` version pinned
in `e2e/package-lock.json`, headless Chromium, in-memory profile). Start the app with `make up`, then use its tools
(`browser_navigate` to `http://localhost:5173`, `browser_snapshot`, `browser_click`, `browser_take_screenshot`, …):
the UI opens signed in as Dev User. Screenshots and page snapshots are written to `build/playwright-mcp/`. The first
start installs `e2e/` dependencies and Chromium if they're missing. The `verify-ui` skill is the checklist for using it.

### Claude Code harness (`.claude/`)

- `settings.json` (committed; `.claude/settings.local.json` is personal and gitignored):
  - Permissions: everything the verify loop needs runs without a prompt: the `make` targets (except
    `reset-db`), `./gradlew`, the frontend's npm/npx tools, Playwright, read-only git plus `add`, `commit`, `switch`,
    `checkout -b`, `restore`, the Playwright MCP, and edits to the source, scripts and docs. Asks first: edits to
    `.claude/`, the git hooks, the gitleaks allowlist, `deploy.sh`, the ESLint/knip baselines and the package
    manifests and lockfiles; `git push`; `make reset-db`. Denied: reading or editing `.env` (production secrets),
    `./deploy.sh`, force pushes, skipping hooks (`--no-verify`, `LEFTHOOK=0`). Add a rule when a routine,
    safe command prompts; keep anything outward-facing or destructive out of `allow`.
  - Write commands so they match: `make check`, `make test 2>&1 | tail -40` and the like run without a prompt, but a
    shell expansion (`${PIPESTATUS[0]}`, `$(…)`), a `for` loop or `awk`, or a `cd` outside the repo makes the whole
    command need approval. `make` already prints one PASS/FAIL line per step and exits non-zero on failure; read
    files with the Read and Grep tools, and logs in `build/logs/`.
  - Enables the `playwright` server from `.mcp.json`.
- Hooks (`.claude/hooks/`, need `jq`):
  - `format-file.sh` (after Edit/Write): Prettier on a `recipe-ui/` file, Spotless (`spotlessApply
    -PspotlessIdeHook=<file>`, ~1 s) on a `src/**/*.java` file. Never blocks.
  - `stop-checks.sh` (when Claude ends a turn): runs `make check-frontend` if `recipe-ui/` or `openapi.json` has
    uncommitted changes, `make check-backend` if `src/`, the Gradle files, `lombok.config` or `openapi.json` do
    (~10–40 s). On failure it blocks the stop and hands back the FAIL lines with their log tails. It fingerprints
    each side's diff (untracked files included, so Bash edits count) in `build/claude-hooks/` and doesn't rerun a
    fingerprint it has seen: no cost when nothing changed, and no loop when a failure is left as is (the user gets a
    warning). Off for a session: `CLAUDE_STOP_CHECKS=0`.
- Skills (`.claude/skills/`): `verify-ui` (start the stack, walk the changed flow in the Playwright MCP as Dev User,
  check the console, screenshot) and `new-migration` (Flyway migration plus entity, seed, `DatabaseCleaner`, docs,
  `make test`).

### Lower-level commands

Use these only when `make` has no target for what you need.

```bash
./gradlew test                     # backend tests without a database or Docker (what make check runs)
./gradlew integrationTest          # @PostgresTest classes against a Testcontainers Postgres (needs Docker)
./gradlew architectureTest         # ArchUnit rules (ArchitectureTest); not part of ./gradlew test
./gradlew spotlessApply            # format Java (spotlessCheck: verify only)
./gradlew jacocoTestReport         # coverage of the non-DB tests: build/reports/jacoco/test/html
./gradlew jacocoAllReport          # coverage of all backend tests (needs Docker): build/reports/jacoco/all/html
./gradlew bootRun                  # backend on :8080; Spring Boot Docker Compose support starts compose.yaml
cd recipe-ui && npm run dev        # frontend on :5173, proxies /api/* to :8080
cd recipe-ui && npm test           # Vitest, single run, with the coverage minimum (report: recipe-ui/coverage/)
cd recipe-ui && npm run test:watch # Vitest, watch mode: never run this unattended, it doesn't exit
cd recipe-ui && npm run lint       # ESLint (type-aware; warnings fail too)
cd recipe-ui && npm run format     # Prettier (format:check: verify only)
cd recipe-ui && npm run knip       # knip against knip-baseline.json (-- --prune drops fixed findings)
cd recipe-ui && npm run api:types  # regenerate src/generated/openapi.ts from openapi.json (api:check: verify only)
./gradlew openApiSpec              # regenerate openapi.json from the controllers (make api runs both)
cd recipe-ui && npm run arch       # dependency-cruiser rules (.dependency-cruiser.mjs)
cd recipe-ui && npm run typecheck  # tsc -b
cd recipe-ui && npm run build      # type check + production bundle
cd e2e && npx playwright test      # e2e suite against a running stack: E2E_BASE_URL=http://localhost:5173 for make up
cd e2e && npx tsc --noEmit         # type check the e2e suite (make e2e does this first)
```

DB-backed tests never use the dev database: they get their own Postgres container (see Testing).

---

## Local setup

- Java 21, Node ^20.19, ^22.12 or >=24 (`.nvmrc`: 24; Vite 7 needs 20.19+/22.12+, dependency-cruiser refuses 23),
  Docker.
- `recipe-ui/package-lock.json` must satisfy `npm ci` under npm 10 (the `node:20-alpine` image in
  `recipe-ui/Dockerfile`). npm 11 can write a lock npm 10 rejects (missing optional peers such as `@emnapi/*`); after
  changing dependencies, regenerate it there:
  `docker run --rm -v "$PWD/recipe-ui:/app" -w /app node:20-alpine npm install --package-lock-only --ignore-scripts`.
- Postgres: `docker compose up` (`compose.yaml`; `localhost:5432`, db `mydatabase`, user `myuser`, password `secret`).
  `./gradlew bootRun` also starts it via Spring Boot Docker Compose support.
- Auth0 config, both gitignored:
  - `application-local.yaml` in the repo root (imported by `application.yaml`): JWT `issuer-uri` and `audiences`.
  - `recipe-ui/.env.local`: `VITE_AUTH0_DOMAIN`, `VITE_AUTH0_CLIENT_ID`, `VITE_AUTH0_AUDIENCE`.
- AI import: `anthropic.mode` (env `ANTHROPIC_MODE`) is `real` by default and needs `ANTHROPIC_API_KEY`; every
  call costs money. Under the `dev` and `e2e` profiles it defaults to `stub`: recorded fixtures, no key, no cost.
  `record` calls the real API and writes each response as a fixture to `build/anthropic-recordings/`. `stub` and
  `record` fail startup outside `dev`/`e2e`.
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
├── Makefile                       # entry point: help, doctor, hooks, check, test, format, api, lock, audit, java-warnings, up/down, e2e
├── scripts/harness/               # step.sh (logging step runner), doctor.sh, baseline-counts.sh (baselined counts),
│                                  #   tools.sh (pinned lefthook, gitleaks, osv-scanner in .tools/), with-node.sh
├── lefthook.yml, .gitleaks.toml   # git hooks (make hooks) and the secret scan's allowlist
├── gradle.lockfile                # every resolved backend dependency version (make lock); scanned by make audit
├── scripts/dev/                   # stack.sh (make up/down/status/logs/seed/reset-db), seed.sql
├── scripts/e2e/                   # run.sh (make e2e: throwaway stack + Playwright), playwright-mcp.sh (.mcp.json)
├── openapi.json                   # API contract, generated by `make api` (see API); never edit by hand
├── e2e/                           # Playwright suite: own package.json; tests/*.spec.ts, tests/fixtures.ts
├── src/main/java/com/maxgarfinkel/recipes/
│   ├── SecurityConfig.java        # every request needs a JWT; stateless; adds UserSyncFilter
│   ├── UserSyncFilter.java        # creates/updates app_user from the JWT sub + name
│   ├── ControllerAdvice.java      # global exception → HTTP mapping (ItemNotFound → 404)
│   ├── LocalCorsConfig.java       # permissive CORS, only under the `local` profile
│   ├── OpenApiConfig.java         # fixed parts of the OpenAPI description (title, server "/", bearer scheme)
│   ├── devauth/                   # dev login bypass (dev/e2e profiles) and its startup guard
│   ├── PageResponse.java          # paged response wrapper
│   ├── recipe/                    # recipes and their ingredient quantities
│   │   └── importing/             # URL/photo import pipeline (see below)
│   ├── ingredient/                # ingredients and ingredient aliases
│   ├── unit/                      # units of measurement (read-only)
│   └── user/                      # AppUser, synced from Auth0
├── src/main/resources/
│   ├── application.yaml           # env-var driven config; imports ./application-local.yaml
│   ├── application-{dev,e2e}.yaml # anthropic.mode defaults to stub
│   ├── dev-fixtures/              # dev/e2e only: fixture recipe pages and Anthropic stub responses (README inside)
│   ├── db/migration/              # Flyway V1–V9
│   ├── prompts/                   # LLM prompts (v3 is live; earlier versions kept)
│   └── schema/                    # JSON schema the LLM output is validated against
├── src/test/java/...              # JUnit 5; DB-backed classes are @PostgresTest (Testcontainers);
│                                  #   architecture/ArchitectureTest (ArchUnit)
├── src/test/resources/            # archunit.properties, archunit_store/ (frozen ArchUnit violations)
├── recipe-ui/src/
│   ├── main.tsx                   # entry point: router + AuthProvider + App
│   ├── App.tsx                    # routes, behind ProtectedRoute
│   ├── api.ts                     # Axios instance (baseURL from VITE_API_BASE)
│   ├── apiHooks.ts                # React hooks for every API call
│   ├── Types.ts                   # hand-written copies of the backend DTOs (V2 moves the app to generated/)
│   ├── generated/openapi.ts       # API types generated from openapi.json by `make api`; not used yet (V2)
│   ├── auth/                      # AppAuth abstraction, Auth0/dev providers, ProtectedRoute, AuthInterceptor
│   ├── context/ToastContext.tsx   # toast notifications
│   ├── hooks/useAsync.ts
│   ├── recipe/                    # list, detail, editor pages
│   │   └── importing/             # import page and preview form
│   ├── Ingredient/                # ingredient search, selector, manage page
│   ├── Unit/                      # immutable unit classes with conversion
│   └── testUtils/                 # deferred() promise helper, Vitest setup
├── .mcp.json                      # Playwright MCP server for interactive browser checks
├── .claude/                       # Claude Code: settings.json (permissions, hooks), hooks/, skills/ (see Claude Code harness)
├── compose.yaml                   # local Postgres
├── compose.prod.yaml, Dockerfile, recipe-ui/Dockerfile, Caddyfile, deploy.sh   # production
└── README.md                      # human setup and production deployment guide
```

---

## Architecture

### Backend: feature packages, layered

Each feature package follows `Controller → Service → Repository → JPA entity`, with DTOs at the API boundary.
ArchUnit enforces the layering, package cycles and naming (see Testing, "Architecture rules").

- **Controller:** maps HTTP requests to service calls. HTTP details don't leak below this layer.
- **Service:** application logic; delegates persistence to repositories.
- **JPA entity:** both domain object and persistence entity.
- **DTO:** the API contract; keeps entities (and their cycles) out of JSON.
- Lombok (`@RequiredArgsConstructor`, `@Getter`, `@Setter`) for boilerplate.
- Dependency locking (`build.gradle`, strict): every configuration resolves exactly the versions in
  `gradle.lockfile`. After adding, removing or bumping a dependency or plugin-provided one, run `make lock` and commit
  the lockfile with the change. The `Dockerfile` copies it into the image build.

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
- `AnthropicClient` is an interface; `AnthropicClientConfig` picks the implementation from `anthropic.mode`:
  `HttpAnthropicClient` (real), `StubAnthropicClient` (replays `dev-fixtures/anthropic/*.json`, matched by purpose
  and `inputContains`), `RecordingAnthropicClient` (real + writes fixtures). Callers pass an `AnthropicCall` (purpose +
  input: page text, ingredient JSON, or image SHA-256) so the stub can pick a fixture. Models come from
  `anthropic.llm-model` / `anthropic.vision-model`. Backend unit tests mock the interface.
- Under `dev`/`e2e`, `FixturePages` serves `http://recipes.test/<name>` from `dev-fixtures/pages/<name>.html`, so URL
  import works offline (`pomodoro`: schema.org path; `flatbread`: LLM path).

### Auth

- Backend: OAuth2 resource server; every endpoint needs a valid Auth0 JWT (`AUTH0_ISSUER_URI`, `AUTH0_AUDIENCE`),
  except `GET /actuator/health` (Actuator, status only; Caddy doesn't proxy it in production).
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

### API contract (`openapi.json`)

- `openapi.json` (repo root, committed) is the OpenAPI description springdoc builds from the controllers and DTOs.
  `recipe-ui/src/generated/openapi.ts` holds TypeScript types generated from it (`recipe-ui/scripts/api-types.mjs`,
  openapi-typescript). Never edit either by hand: change the backend, run `make api`, commit both.
- Two checks keep them honest, both in `make check`: `OpenApiSpecTest` (a `@WebMvcTest` of every controller, in
  `./gradlew test`) fails when `openapi.json` differs from what the controllers give, naming the first differing
  line; `npm run api:check` (step `frontend-api-types`) fails when `openapi.ts` differs from what `openapi.json`
  gives. `./gradlew openApiSpec` runs `OpenApiSpecTest` in write mode (`-Dopenapi.update=true`).
- A new controller's services must be added as `@MockBean`s in `OpenApiSpecTest`, or its context fails to start.
- `GET /v3/api-docs` serves the live description under the `dev` and `e2e` profiles (with the dev token). It is off
  otherwise (`springdoc.api-docs.enabled`), and Caddy only proxies `/api/*`.
- The generated types are what the backend declares, which is looser than `Types.ts` in places (every property
  optional, ids `number`, `extractionSource` a plain string). Moving the app to them is V2.

---

## Database migrations (Flyway)

Add a new `V<n>__<Name>.sql`; never edit an applied migration. Hibernate runs with `ddl-auto: validate`: the app
(and every `@PostgresTest`) fails to start if an entity doesn't match the migrated schema, so change the entity and
the migration together. Column types Hibernate would guess wrong are declared on the entity
(`columnDefinition = "numeric"` for the `DECIMAL` columns mapped to `double`).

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
  on a random port), `RecipeJPATest`, `RecipesApplicationTests`, `TestDatabaseIsolationTest`, and the `dev`-profile
  app tests (`DevAuthIntegrationTest`, `StubImportIntegrationTest`). The annotation
  tags the class `db` (so only `integrationTest` runs it) and points the datasource at `TestDatabase`: one
  Testcontainers Postgres per test JVM, image pinned to the production one (`TestDatabaseImageTest` checks it
  against `compose.prod.yaml`).
- Every Gradle test JVM gets an unresolvable `spring.datasource.url`, so a DB test missing `@PostgresTest`
  fails with `UnknownHostException: use-PostgresTest-annotation.invalid` instead of reaching a real database.
- Every Gradle test JVM also runs without the shell's `ANTHROPIC_*` variables, so no test reaches the real Anthropic
  API (or costs money) and coverage doesn't depend on the shell. Tests mock `AnthropicClient`, use the `dev`
  profile's stub, or (`HttpAnthropicClientTest`) point the real client at a local server.
- `./gradlew test` runs everything else: `@WebMvcTest` controller tests and plain unit tests.
- `DatabaseCleaner.clean(jdbcTemplate)` (called before each test by `SpringTestBase` and `RecipeJPATest`)
  truncates every public table and restarts every sequence, read from the catalog: new tables need no change.
  It keeps `flyway_schema_history` and `unit` (seeded by migrations); add a table to `REFERENCE_TABLES` if a new
  migration seeds data the app needs.
- `SeedData.apply(jdbc)` loads `scripts/dev/seed.sql`; `SeedDataTest` proves it applies (twice) to a freshly
  migrated database, so a migration that breaks the seed fails `make test`. Update the seed with the migration.
- Testcontainers is pinned to 1.21.4 in `build.gradle`: the version Spring Boot 3.3.5 manages can't talk to
  Docker Engine 29+.

### Frontend (Vitest, jsdom, React Testing Library)

- Axios is mocked in hook tests. `App.test.tsx` instead swaps the real Axios instance's adapter, to check the
  bearer token each auth provider sends.
- No automatic cleanup between tests (Vitest globals are off): call `cleanup()` in `afterEach` when a file renders
  more than once.
- `testUtils/deferred.ts` gives controllable promises for loading/error states.

### End-to-end (Playwright, `e2e/`)

- `make e2e` (see Commands). One spec file per flow: browse, create, edit, delete, import (URL schema.org, URL LLM,
  photo, error), manage ingredients. Tests run one at a time against one database.
- `tests/fixtures.ts`: import `test`/`expect` from there, not from `@playwright/test`. It fails any test that sees an
  uncaught page error, a console error, a 5xx from the API or a failed page/asset request, and gives an `api` helper
  that calls the backend as the dev user to set up data. The browser itself gets no token: the UI must send it.
- Tests may read the seed data but must not change it: create what they change (via `api`), named with `unique()`, so
  the suite also passes when re-run against a long-lived stack.
- Import tests rely on `dev-fixtures/` (pages and Anthropic stub responses); change those and the tests together.
- Prefer roles, labels and visible text for locators; the app has no test ids.

### Backend static analysis (`build.gradle`)

- Formatting: Spotless with palantir-java-format, unused imports removed. `make check` fails on unformatted Java;
  `make format` fixes it. The reformat commit is listed in `.git-blame-ignore-revs`.
- Compile: `-Xlint:all` (minus `processing`), Error Prone's default checks, and NullAway on main code (the
  `com.maxgarfinkel.recipes` packages; null-annotate with `org.jspecify.annotations.Nullable`). All with `-Werror`,
  for main and test code, so any new hit fails `make check`.
- Baseline: rules and classes that had hits when this was added are listed at the top of the static-analysis block
  in `build.gradle` (`baselineErrorProneChecks`, `baselineXlint`, `baselineNullAwayClasses`) and are off in the normal
  build. That is the only place they're listed; `make java-warnings` shows their hits. Don't add to these lists: fix
  new hits. When you fix all hits of an entry, delete the entry.
- Coverage: JaCoCo minimums (line and branch) in `coverageMinimums`: `test` for the non-DB tests (`make check`), `all`
  for all backend tests (`make test`). Raise them when coverage rises; never lower them. `lombok.config` marks
  Lombok-generated code so JaCoCo skips it.

### Architecture rules

- Backend, ArchUnit (`src/test/java/.../architecture/ArchitectureTest.java`, `./gradlew architectureTest`, in
  `make check` and `make test`): Controller → Service (`@Service`/`@Component`) → Repository layering; controllers
  don't depend on `@Entity` classes; `@Service` classes and repositories don't use HTTP/servlet types; no cycles
  between packages (each package under `com.maxgarfinkel.recipes` is a slice, the root package too); naming
  (`@RestController` ↔ `*Controller`, `@Service` ↔ `*Service`, Spring Data repositories ↔ `*Repository` interfaces,
  `@Configuration` → `*Config`, exceptions → `*Exception`).
- Frozen violations: the two rules wrapped in `FreezingArchRule.freeze` (package cycles, exception naming) had
  violations when H7 added them. Those are recorded in `src/test/resources/archunit_store/`; only new ones fail.
  Cycles are matched by their path of packages, so dependencies inside a frozen cycle may change, but a cycle through
  a new path fails. When a frozen violation is fixed, ArchUnit removes it from the store on the next run: commit that
  change. Every other rule is a hard gate. Don't freeze a new rule or add to the store (`allowStoreCreation=false`;
  `-ParchunitCreateStore` exists only for that): fix the violations. Clearing the store is V4.
- Frontend, dependency-cruiser (`recipe-ui/.dependency-cruiser.mjs`, `npm run arch`, in `make check`): no circular
  imports; shared code (`api.ts`, `apiHooks.ts`, `Types.ts`, `auth/`, `context/`, `hooks/`, `Unit/`, `testUtils/`)
  doesn't import feature folders (`recipe/`, `Ingredient/`) or the app shell (`main.tsx`, `App.tsx`, `Header.tsx`);
  features don't import the shell; `Ingredient/` doesn't import `recipe/`; `recipe/` doesn't import
  `recipe/importing/`; `testUtils/` only from `*.test.ts(x)`; production code imports no test file and no
  devDependency; only `auth/` imports `@auth0/*`; every import resolves. No baseline: src/ had no violations.
- `make check` prints the frozen count per rule under each architecture step (`scripts/harness/baseline-counts.sh`).

### Frontend static analysis (`recipe-ui/`)

- Formatting: Prettier 3 (pinned exactly; `.prettierrc.json`: 4-space, width 120, single quotes). `make check` fails
  on unformatted files; `make format` fixes them. `package.json` is left to npm. The reformat commit is listed in
  `.git-blame-ignore-revs`.
- Lint (`eslint.config.js`): typescript-eslint `strictTypeChecked` (type-aware, reads the TS projects), React Hooks,
  React Refresh, jsx-a11y `recommended`; on `*.test.ts(x)` also Testing Library (`flat/react`, minus
  `no-manual-cleanup`: see the cleanup rule above) and `@vitest/eslint-plugin` `recommended`; `eslint-config-prettier`
  last. `--max-warnings 0`, so set new rules to error. `@vitest/eslint-plugin` is pinned to 1.6.27: later versions
  need TypeScript 6 (U3).
- Lint baseline: `eslint-suppressions.json` records the hits that existed when H8 added these rules (ESLint bulk
  suppressions, a count per file and rule), cleared by V1. Don't add to it: fix new errors. A new hit of a rule a file
  already has suppressed still fails, since the count rises. When you fix a suppressed one, run
  `npx eslint . --prune-suppressions` in `recipe-ui/`.
- knip (`npm run knip` → `scripts/knip-baseline.mjs`): unused files, exports, types and dependencies. Findings that
  existed at H8 are in `knip-baseline.json` (type, file, name; no line numbers), cleared by V2. A new finding fails;
  a fixed one is reported until `npm run knip -- --prune` removes it (commit that). Don't add to the baseline: fix the
  finding, or configure knip in a `knip.json` if it is wrong.
- Coverage: Vitest v8 coverage of `src/` (tests, `testUtils/` excluded), minimums in `vite.config.ts`
  (`test.coverage.thresholds`), set at H8's levels rounded down. Raise them when coverage rises; never lower them.
- `src/generated/` (`make api`) is left out of Prettier, ESLint, knip and coverage: `api:check` compares it byte for
  byte instead. It is still type-checked.

---

## Key configuration files

| File | Purpose |
|---|---|
| `Makefile` | Entry point targets |
| `lefthook.yml` | Git hooks: gitleaks + staged format/lint on commit, `make check` on push (`make hooks`) |
| `.gitleaks.toml` | gitleaks: default rules plus the allowlisted dev token |
| `scripts/harness/tools.sh` | Pinned versions and SHA-256 checksums of lefthook, gitleaks, osv-scanner |
| `gradle.lockfile` | Locked backend dependency versions (`make lock`; strict) |
| `build.gradle` | Spring Boot 3.3.5, dependencies, dependency locking, `test` / `integrationTest` / `architectureTest` split, datasource guard, Spotless, Error Prone / NullAway / `-Xlint` with their baseline, JaCoCo minimums |
| `src/test/resources/archunit.properties` | ArchUnit: frozen-violation store location; store creation off |
| `recipe-ui/.dependency-cruiser.mjs` | Frontend dependency rules |
| `lombok.config` | Marks Lombok-generated code (`@lombok.Generated`) so coverage ignores it |
| `.git-blame-ignore-revs` | Mechanical commits (the H6 and H8 reformats) for `git blame --ignore-revs-file` |
| `src/main/resources/application.yaml` | Datasource, Auth0, Anthropic, upload limits (env vars with local defaults) |
| `recipe-ui/vite.config.ts` | React + Tailwind plugins, `/api` proxy (target `API_PROXY_TARGET`, default `:8080`; also used by `vite preview`), Vitest config with coverage minimums |
| `e2e/playwright.config.ts` | Playwright: base URL `E2E_BASE_URL` (default `:14173`), 1 worker, traces/screenshots on failure into `build/e2e/` |
| `.mcp.json` | Playwright MCP server for Claude Code |
| `.claude/settings.json` | Claude Code permissions and hooks (format on edit, checks on stop); see Claude Code harness |
| `recipe-ui/eslint.config.js` | ESLint: typescript-eslint strictTypeChecked, React Hooks, React Refresh, jsx-a11y, Testing Library, Vitest; ignores `dist/`, `coverage/` |
| `recipe-ui/eslint-suppressions.json` / `recipe-ui/knip-baseline.json` | Baselined ESLint hits (V1) / knip findings (V2) |
| `recipe-ui/knip.json` | knip config: ignores `src/generated/` (unused until V2) |
| `openapi.json` | API contract (`make api`); see API |
| `recipe-ui/.prettierrc.json` / `.prettierignore` | Frontend formatting |
| `recipe-ui/tsconfig.app.json` | Strict TypeScript, no unused locals/parameters |
| `compose.yaml` / `compose.prod.yaml` | Local Postgres / production stack |
| `.env.example` | Production environment variables |
