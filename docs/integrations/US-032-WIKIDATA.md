# US-032: Wikidata laboratory puzzle

## Selected source and use case

For Demo v0.7, the first public data source is Wikidata. The laboratory mission has one configurable external-fact puzzle: the server retrieves a configured Wikidata entity, shows its label and configured clue property, and checks the player's submission against a configured answer property. The example configuration uses iron (Q677), its symbol (P246), and its atomic number (P1086). The browser only talks to EscapeHub.

The player-facing dynamic puzzle definition is in `escapehub.puzzles.dynamic` in `application.yml`; its id matches an entry in `escapehub.integrations.wikidata.puzzles`. Adding or changing a puzzle's entity, clue property, answer property, label language, answer type, or prompt template is configuration work. The adapter handles the Wikidata response shape, while the general puzzle answer flow consumes only the internal `PuzzleFact`.

## Request and transformation

- Endpoint template: `https://www.wikidata.org/wiki/Special:EntityData/{itemId}.json`
- Example configured item: `Q677` (iron)
- Request location: `WikidataElementFactProvider` in `integration.wikidata`
- Application boundary: `PuzzleFactProvider`
- Internal representation: `PuzzleFact(prompt, answer)`
- Provider fields used in the example: English label (`labels.en.value`), element symbol (claim `P246`), and atomic number (claim `P1086` quantity `amount`)
- Validation: the configured entity, label, clue property, and answer property must exist. The selected answer is checked against its configured type (`TEXT` or positive integer). Invalid or unavailable data shows a temporary-unavailable prompt for the dynamic puzzle while the other puzzles remain available. Submitting the dynamic puzzle returns HTTP 503; missing or invalid data is never treated as an answer.

The provider maps the Wikidata JSON into `PuzzleFact` before gameplay sees it. The configured prompt template can use the entity label, clue value, and answer label. The expected answer stays server-side and is used by `SubmitPuzzleAnswerService`; neither controller nor core puzzle rules read the provider JSON.

## Configuration

Defaults are in `src/main/resources/application.yml`. Override them with environment variables when needed:

| Environment variable | Purpose | Default |
| --- | --- | --- |
| `WIKIDATA_ENTITY_DATA_URL_TEMPLATE` | Full entity endpoint template; must contain `{itemId}` | `https://www.wikidata.org/wiki/Special:EntityData/{itemId}.json` |
| `WIKIDATA_USER_AGENT` | Identifies this server to Wikimedia | `EscapeHub/0.7 (project GitHub URL)` |
| `WIKIDATA_FACT_ITEM_ID` | Example entity used by the configured puzzle | `Q677` |

Each configured Wikidata puzzle entry provides `item-id`, `language`, `clue-property-id`, `answer-property-id`, `answer-label`, `answer-type` (`TEXT` or `POSITIVE_INTEGER`), and a `prompt-template` using `{label}`, `{clue}`, and `{answerLabel}`. The dynamic puzzle's id/title/prompt are maintained separately under `escapehub.puzzles.dynamic` so core puzzle rules do not depend on Wikidata property identifiers.

No API key or browser-side secret is required. The server sends the configured User-Agent with the request.

## Usage restrictions and limitations

Wikimedia requires a meaningful User-Agent for API requests and applies usage/rate limits. Keep requests server-side, identify this application, and avoid unnecessary calls. Wikidata's structured data is published under CC0; this puzzle currently uses factual values and does not copy article text or images. US-035 captures the mapped prompt and answer once for the active mission run; puzzle listing and answer validation reuse that same snapshot. See [US-035 external data snapshots](US-035-EXTERNAL-DATA-SNAPSHOTS.md) for the scope, refresh policy, and restart limitation.

Sources: [Wikidata entity data access](https://www.wikidata.org/wiki/Wikidata%3AData_access/en), [Wikimedia API access policy](https://www.mediawiki.org/wiki/Wikimedia_APIs/Access_policy), [Wikidata licensing](https://www.wikidata.org/wiki/Wikidata:Copyright).
