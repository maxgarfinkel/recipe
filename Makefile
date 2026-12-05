# Single entry point for building, checking and (later) running the app.
# Full logs: build/logs/<step>.log. Terminal output is a one-line result per step.
# Run `make` or `make help` for the list of targets.

SHELL := /bin/bash
.DEFAULT_GOAL := help

STEP   := scripts/harness/step.sh
GRADLE := ./gradlew --console=plain
NPM    := npm --prefix recipe-ui
UI_DEPS := recipe-ui/node_modules/.package-lock.json

.PHONY: help doctor check check-frontend check-backend

help: ## List targets
	@echo "Usage: make <target>"
	@echo
	@grep -E '^[a-zA-Z_-]+:.*?## ' $(MAKEFILE_LIST) | awk 'BEGIN {FS = ":.*?## "}; {printf "  \033[36m%-16s\033[0m %s\n", $$1, $$2}'

doctor: ## Check Java, Node and the Docker daemon
	@scripts/harness/doctor.sh

check: ## Fast checks, no Docker needed: frontend lint, types, unit tests; backend compile + non-DB tests
	@echo "make check  (logs in build/logs/)"
	@failed=0; \
	$(MAKE) --no-print-directory check-frontend || failed=1; \
	$(MAKE) --no-print-directory check-backend  || failed=1; \
	if [ $$failed -eq 0 ]; then echo "check: PASS"; else echo "check: FAIL (see logs above)"; fi; \
	exit $$failed

check-frontend: $(UI_DEPS) ## Frontend lint, type check and unit tests
	@failed=0; \
	$(STEP) frontend-lint      $(NPM) run lint      || failed=1; \
	$(STEP) frontend-typecheck $(NPM) run typecheck || failed=1; \
	$(STEP) frontend-test      $(NPM) test          || failed=1; \
	exit $$failed

check-backend: ## Backend compile and tests that need no database
	@failed=0; \
	$(STEP) backend-compile   $(GRADLE) compileJava compileTestJava || failed=1; \
	$(STEP) backend-unit-test $(GRADLE) unitTest                    || failed=1; \
	exit $$failed

# Install frontend dependencies when the lockfile changes.
$(UI_DEPS): recipe-ui/package-lock.json
	@$(STEP) frontend-install $(NPM) ci
