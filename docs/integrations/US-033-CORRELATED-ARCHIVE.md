# US-033: Correlated Wikidata and Open Library archive puzzle

## Selected sources and use case

US-033 extends the US-032 `PuzzleFactProvider` boundary with a second public data source (**Open Library**) and a sequential, cross-source correlation flow:

1. **Source 1 — Wikidata (`Special:EntityData/{itemId}.json`):** Retrieves a configured scientific/historical work (default: `Q20124`, *On the Origin of Species*), extracting its English label (`labels.en.value`), the earliest non-deprecated publication year from `P577`, and the first valid non-deprecated Open Library Work ID (`OL...W`) from `P648`.
2. **Source 2 — Open Library (`https://openlibrary.org/works/{workId}.json`):** Uses the `workId` discovered from Wikidata's `P648` claim to query Open Library server-side, extracting the canonical work key (`key`), `title`, and 4-digit year from `first_publish_date`.

Both sources are accessed exclusively server-side through `RestClient` and transformed into internal records (`WikidataWork`, `OpenLibraryWork`) before correlation. Core puzzle rules consume only `PuzzleFact(prompt, answer)`.

## Correlation rule

`CorrelatedArchiveFactProvider` enforces an explicit, deterministic correlation rule:
- The Open Library `workId` returned by Source 2 must match the `P648` identifier discovered in Source 1.
- The normalized titles from Wikidata and Open Library must match (exact match or containment after case-folding and punctuation normalization).
- The earliest non-deprecated 4-digit publication year from Wikidata (`P577`) must equal the 4-digit publication year from Open Library (`first_publish_date`).

If either source is unavailable, returns incomplete/malformed data, or fails any correlation check, `PuzzleFactUnavailableException` is thrown (HTTP 503) and no puzzle answer is accepted.

## Configuration

| Environment variable | Purpose | Default |
| --- | --- | --- |
| `OPEN_LIBRARY_WORK_URL_TEMPLATE` | Open Library work endpoint template (must contain `{workId}`) | `https://openlibrary.org/works/{workId}.json` |
| `OPEN_LIBRARY_USER_AGENT` | User-Agent header sent to Open Library | `EscapeHub/0.7 (https://github.com/Eragon-24/EscapeHUB-Semester-Project)` |
| `CORRELATED_WIKIDATA_ITEM_ID` | Wikidata entity id for the correlated archive puzzle | `Q20124` |