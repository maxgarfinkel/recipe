# Single entry point for building, checking and running the app.
# Full logs: build/logs/<step>.log. Terminal output is a one-line result per step.
# Run `make` or `make help` for the list of targets.

SHELL := /bin/bash
.DEFAULT_GOAL := help

STEP   := scripts/harness/step.sh
STACK  := scripts/dev/stack.sh
BASELINES := scripts/harness/baseline-counts.sh
GRADLE := ./gradlew --console=plain
NPM    := npm --prefix recipe-ui
UI_DEPS := recipe-ui/node_modules/.package-lock.json
TOOLS  := scripts/harness/tools.sh
LOCKFILES := recipe-ui/package-lock.json e2e/package-lock.json gradle.lockfile

.PHONY: help doctor hooks check check-frontend check-backend java-warnings format api lock audit test e2e require-docker up down status logs seed reset-db

help: ## List targets
	@echo "Usage: make <target>"
	@echo
	@grep -E '^[a-zA-Z_-]+:.*?## ' $(MAKEFILE_LIST) | awk 'BEGIN {FS = ":.*?## "}; {printf "  \033[36m%-16s\033[0m %s\n", $$1, $$2}'

doctor: ## Check Java, Node, the Docker daemon and the git hooks
	@scripts/harness/doctor.sh

hooks: ## Install the git hooks (lefthook.yml: gitleaks + format + lint on commit, make check on push) and the pinned tools they use
	@$(TOOLS) install
	@$(TOOLS) lefthook install

check: ## Fast checks, no Docker needed: frontend format, lint, types, unit tests + coverage, knip, bundle check, architecture, API types; backend format, compile, non-DB tests (API contract included), architecture
	@echo "make check  (logs in build/logs/)"
	@failed=0; \
	$(MAKE) --no-print-directory check-frontend || failed=1; \
	$(MAKE) --no-print-directory check-backend  || failed=1; \
	if [ $$failed -eq 0 ]; then echo "check: PASS"; else echo "check: FAIL (see logs above)"; fi; \
	exit $$failed

check-frontend: $(UI_DEPS) ## Frontend format, lint, type check, unit tests with coverage minimum, knip, the no-dev-auth bundle check, dependency rules and generated API types
	@failed=0; \
	$(STEP) frontend-format       $(NPM) run format:check || failed=1; \
	$(STEP) frontend-lint         $(NPM) run lint         || failed=1; \
	$(BASELINES) eslint; \
	$(STEP) frontend-typecheck    $(NPM) run typecheck    || failed=1; \
	$(STEP) frontend-test         $(NPM) test             || failed=1; \
	$(STEP) frontend-knip         $(NPM) run knip         || failed=1; \
	$(BASELINES) knip; \
	$(STEP) frontend-bundle-check $(NPM) run test:bundle  || failed=1; \
	$(STEP) frontend-architecture $(NPM) run arch         || failed=1; \
	$(BASELINES) frontend; \
	$(STEP) frontend-api-types    $(NPM) run api:check    || failed=1; \
	exit $$failed

check-backend: ## Backend format, compile (-Xlint, Error Prone, NullAway), non-DB tests, coverage minimum, ArchUnit rules
	@failed=0; \
	$(STEP) backend-format       $(GRADLE) spotlessCheck                 || failed=1; \
	$(STEP) backend-compile      $(GRADLE) compileJava compileTestJava   || failed=1; \
	$(STEP) backend-unit-test    $(GRADLE) test                          || failed=1; \
	$(STEP) backend-coverage     $(GRADLE) jacocoTestReport jacocoTestCoverageVerification || failed=1; \
	$(STEP) backend-architecture $(GRADLE) architectureTest              || failed=1; \
	$(BASELINES) backend; \
	exit $$failed

java-warnings: ## List the backend's baselined static-analysis hits (the V3 work list); never fails on them
	@$(STEP) java-warnings $(GRADLE) compileJava --rerun compileTestJava --rerun -PjavaWarnings && \
	  grep -oE 'warning: \[[A-Za-z]+\]' build/logs/java-warnings.log | sort | uniq -c | sort -rn; \
	  echo "Full list: build/logs/java-warnings.log"

format: $(UI_DEPS) ## Format the backend (Spotless) and frontend (Prettier) sources
	@failed=0; \
	$(STEP) backend-format-apply  $(GRADLE) spotlessApply || failed=1; \
	$(STEP) frontend-format-apply $(NPM) run format       || failed=1; \
	exit $$failed

api: $(UI_DEPS) ## Regenerate the API contract: openapi.json from the controllers, then the frontend's types from it
	@$(STEP) api-openapi-json $(GRADLE) openApiSpec && \
	  $(STEP) api-frontend-types $(NPM) run api:types

lock: ## Rewrite gradle.lockfile after a backend dependency change (commit it)
	@$(STEP) gradle-lock $(GRADLE) dependencies --write-locks && git status --short gradle.lockfile

audit: ## Scan the lockfiles (recipe-ui, e2e, Gradle) for known vulnerabilities with osv-scanner (needs network)
	@$(STEP) audit $(TOOLS) osv-scanner scan source $(addprefix -L ,$(LOCKFILES)); status=$$?; \
	  awk -F'|' '$$2 ~ /osv\.dev/ { gsub(/ /, "", $$8); n[$$8]++ } END { for (f in n) printf "  %5d  %s\n", n[f], f }' build/logs/audit.log; \
	  grep -E '^(Total|No issues found)' build/logs/audit.log | sed 's/^/  /'; \
	  exit $$status

test: require-docker $(UI_DEPS) ## Every test: frontend, backend non-DB and DB-backed (Testcontainers; needs Docker)
	@echo "make test  (logs in build/logs/)"
	@failed=0; \
	$(STEP) frontend-test            $(NPM) test                 || failed=1; \
	$(STEP) frontend-bundle-check    $(NPM) run test:bundle      || failed=1; \
	$(STEP) backend-unit-test        $(GRADLE) test              || failed=1; \
	$(STEP) backend-architecture     $(GRADLE) architectureTest  || failed=1; \
	$(STEP) backend-integration-test $(GRADLE) integrationTest   || failed=1; \
	$(STEP) backend-coverage-all     $(GRADLE) jacocoAllReport jacocoAllCoverageVerification || failed=1; \
	if [ $$failed -eq 0 ]; then echo "test: PASS"; else echo "test: FAIL (see logs above)"; fi; \
	exit $$failed

e2e: $(UI_DEPS) ## Playwright suite (e2e/) against a throwaway stack on ports 15432/18080/14173 (needs Docker). ARGS=<playwright args>
	@echo "make e2e  (stack logs in .run/e2e/, report in build/e2e/report/)"
	@scripts/e2e/run.sh $(ARGS)

up: $(UI_DEPS) ## Start Postgres, backend (dev profile, Anthropic stub) and UI in the background; seed if empty; print URLs
	@$(STACK) up

down: ## Stop the UI, backend and Postgres started by `make up` (database data is kept)
	@$(STACK) down

status: ## Show whether Postgres, backend and UI are running and healthy
	@$(STACK) status

logs: ## Last lines of the backend and UI logs (LINES=50, SERVICE=backend|frontend|postgres)
	@$(STACK) logs

seed: ## Replace the dev database's recipes and ingredients with the deterministic seed data
	@$(STACK) seed

reset-db: ## Drop the dev database schema, re-run the migrations and seed
	@$(STACK) reset-db

require-docker:
	@docker info >/dev/null 2>&1 || { \
	  echo "make test needs a running Docker daemon: DB-backed tests use a Testcontainers Postgres."; \
	  echo "Start Docker (e.g. open -a Docker) and retry. 'make check' runs the tests that need no Docker."; \
	  exit 1; }

# Install frontend dependencies when the lockfile changes.
$(UI_DEPS): recipe-ui/package-lock.json
	@$(STEP) frontend-install $(NPM) ci
