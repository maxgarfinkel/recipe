# Dev fixtures

Used only under the `dev` and `e2e` Spring profiles, so recipe import works offline, free and the same every time.

## `pages/`: URL import without the network

`http://recipes.test/<name>` is served from `pages/<name>.html` (`FixturePages`). `.test` never resolves, so no
real site is shadowed. Other URLs are fetched as usual.

| URL | What it exercises |
|---|---|
| `http://recipes.test/pomodoro` | schema.org JSON-LD → `SchemaOrgExtractor`; lines refined by `ingredient-refinement-pomodoro.json` |
| `http://recipes.test/flatbread` | no JSON-LD → `LlmExtractor`, answered by `text-extraction-flatbread.json` |

## `anthropic/`: the Anthropic stub

With `anthropic.mode=stub` (env `ANTHROPIC_MODE`; the default under `dev` and `e2e`), `StubAnthropicClient`
answers every Messages API call from these files instead of calling Anthropic.

```json
{
  "description": "what it is for",
  "purpose": "TEXT_EXTRACTION | INGREDIENT_REFINEMENT | VISION_EXTRACTION",
  "inputContains": "optional: text that must occur in the call's input",
  "response": { "content": [{ "type": "text", "text": "..." }], "...": "a whole Messages API response" }
}
```

The call's input is the page text (`TEXT_EXTRACTION`), the JSON array of ingredient lines
(`INGREDIENT_REFINEMENT`), or the image's SHA-256 in lower-case hex (`VISION_EXTRACTION`). A call gets the first
fixture of its purpose, by file name, whose `inputContains` occurs in its input; otherwise the purpose's one default
(no `inputContains`); otherwise the call fails like an API error and the importer falls back as it would without
the API.

| File | Answers |
|---|---|
| `ingredient-refinement-pomodoro.json` | the pomodoro page's 6 ingredient lines |
| `text-extraction-flatbread.json` | the flatbread page |
| `text-extraction-default.json` | any other page without schema.org data: a lemon drizzle cake |
| `vision-extraction-default.json` | any photo: shakshuka |

The current files are hand-written in the real response shape. To record real ones, run the backend with
`ANTHROPIC_MODE=record` and `ANTHROPIC_API_KEY` set (costs money): each response is written to
`build/anthropic-recordings/` as a fixture; review it, trim `inputContains`, and copy it here.
