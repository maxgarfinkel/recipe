---
name: verify-ui
description: Check a UI change in the running app, in a real browser, signed in as the dev user — start the local stack, walk the changed flow with the Playwright MCP, read the console, and save a screenshot. Use after changing anything under recipe-ui/, routing, auth, or an API the UI calls, and whenever asked to look at, screenshot or click through the app.
---

# Verify a UI change in the browser

Tests prove behaviour; this proves the page looks and works as intended. Do it after `make check` passes, as step 5
of the verify loop in CLAUDE.md. `make e2e` is the regression suite; this skill is for looking at *this* change.

## 1. Start the stack

```bash
make up        # idempotent: Postgres, backend (dev profile, Anthropic stub), Vite dev server; seeds an empty DB
make status    # all three must say healthy
```

- UI `http://localhost:5173` opens signed in as **Dev User** (no Auth0). API `http://localhost:8080/api/v1/`
  with `Authorization: Bearer dev-token`.
- The Vite dev server hot-reloads frontend edits. A **backend** change needs the jar rebuilt: `make down && make up`.
- If `make up` or `make status` fails: `make logs` (or `make logs SERVICE=backend LINES=100`) before guessing.
  Docker must be running (`make doctor`).

## 2. Drive the flow (Playwright MCP, server `playwright` in `.mcp.json`)

1. `browser_navigate` to the page the change affects (routes are in CLAUDE.md, "Frontend").
2. `browser_snapshot` to read the page as an accessibility tree, and to get element refs for clicks.
3. Walk the changed flow the way a user would: `browser_click`, `browser_type`, `browser_fill_form`,
   `browser_select_option`, `browser_file_upload` (photo import: any image; the Anthropic stub answers).
   URL import works offline against fixture pages: `http://recipes.test/pomodoro` (schema.org path) and
   `http://recipes.test/flatbread` (LLM path).
4. After each step that should change the page, `browser_snapshot` again and check the result is what the change
   intends, including error and empty states, not only the happy path.
5. `browser_console_messages`: there must be no errors. `browser_network_requests`: no 4xx/5xx from `/api/`
   that the flow didn't expect.
6. `browser_take_screenshot` of the final state (and of anything wrong). Files land in `build/playwright-mcp/`.
   Look at the screenshot yourself: layout, overlapping text, missing styles.

Create the data a flow changes through the UI itself; don't edit or delete the seed recipes. `make seed` restores the seed if a check did change it.

## 3. Report

Say which pages and steps you checked, what you saw (quote the snapshot or console when it matters), and give the
screenshot path(s). If something is wrong, fix it and check again; if it's out of scope, say so instead of
leaving it unmentioned.

Leave the stack running unless the user asked otherwise (`make down` stops it; data is kept).
