# US-033 / US-050: Correlated Wikidata and Open Library archive puzzle

## Selected sources and use case

US-033 extends the US-032 `PuzzleFactProvider` boundary with a second public data source (**Open Library**) and a sequential, cross-source correlation flow verified in US-050:

1. **Source 1  EWikidata (`https://www.wikidata.org/wiki/Special:EntityData/{itemId}.json`):**
   `HttpWikidataWorkLookup` retrieves the configured scientific/historical work (default: `Q20124`, *On the Origin of Species*), extracting:
    - its English label (`labels.en.value`),
    - the earliest publication year from `P577` (preferring `preferred` rank claims over `normal` rank claims and ignoring `deprecated` claims),
    - the first valid Open Library Work ID (`OL[1-9][0-9]*W`) from `P648` (preferring `preferred` over `normal` rank).

2. **Source 2  EOpen Library (`HttpOpenLibraryWorkLookup`):**
   Uses the `workId` discovered from Wikidata's `P648` claim to query Open Library server-side in two steps (as finalized in PR #88):
    - **Work endpoint (`https://openlibrary.org/works/{workId}.json`):** Validates that the returned `key` matches `/works/{workId}` and reads the canonical `title` (and optional `first_publish_date`).
    - **Search API (`https://openlibrary.org/search.json?q=key%3A%2Fworks%2F{workId}&fields=key,title,first_publish_year&limit=5`):** Queries Open Library Search for the exact same work key. When a matching `/works/{workId}` document is found, `HttpOpenLibraryWorkLookup` verifies that its normalized `title` correlates with the Work record's `title` and prefers its positive numeric `first_publish_year` (because some Open Library Work records contain missing or inconsistent `first_publish_date` strings).
    - **Fallback to Work endpoint `first_publish_date`:** If the Search API returns no matching work or omits a valid `first_publish_year`, `HttpOpenLibraryWorkLookup` falls back to extracting a 4-digit publication year (`1000`–`2099`) from the Work record's `first_publish_date`. If neither yields a valid year, the lookup fails safely with `PuzzleFactUnavailableException`.

Both sources are accessed exclusively server-side through the shared reliability-protected `RestClient` (US-034) with configured `User-Agent` headers and transformed into internal records (`WikidataWork`, `OpenLibraryWork`) before correlation. Core puzzle rules consume only `PuzzleFact(prompt, answer)`.

## Correlation rule

`CorrelatedArchiveFactProvider` enforces an explicit, deterministic correlation rule without relaxing checks to force availability:
- **Work identity:** The Open Library `workId` returned by Source 2 must match the `P648` identifier discovered in Source 1 (and the Open Library Work/Search record `key` must equal `/works/{workId}`).
- **Title correlation:** The normalized titles from Wikidata and Open Library (and between the Open Library Work and Search records) must match (exact match or containment after lowercasing and punctuation normalization).
- **Publication year agreement:** The earliest non-deprecated 4-digit publication year from Wikidata (`P577`) must equal the verified publication year returned by Open Library (`first_publish_year` from Search API, or fallback `first_publish_date` from Work endpoint).

If either source is unavailable, returns incomplete/malformed data, or fails any correlation check, `PuzzleFactUnavailableException` is thrown (mapped to HTTP `503` on answer submission) and no puzzle answer is accepted or game state mutated.

## Configuration

| Environment variable | Purpose | Default |
| --- | --- | --- |
| `OPEN_LIBRARY_WORK_URL_TEMPLATE` | Open Library work endpoint template (must contain `{workId}`) | `https://openlibrary.org/works/{workId}.json` |
| `OPEN_LIBRARY_USER_AGENT` | User-Agent header sent to Open Library Work and Search endpoints | `EscapeHub/0.7 (https://github.com/Eragon-24/EscapeHUB-Semester-Project)` |
| `CORRELATED_WIKIDATA_ITEM_ID` | Wikidata entity id for the correlated archive puzzle | `Q20124` |

## Verification

- **Automated offline tests (independent of live APIs):**
    - `HttpWikidataWorkLookupTest`: verifies `User-Agent`, `P577` rank/earliest-year selection, `P648` extraction, malformed data rejection, and HTTP 500 handling.
    - `HttpOpenLibraryWorkLookupTest`: verifies Work + Search API requests, `User-Agent`, preference for Search API `first_publish_year`, fallback to Work `first_publish_date`, title/key mismatch rejection, and HTTP 500 handling.
    - `CorrelatedArchiveFactProviderTest`: verifies sequential `P648` $\rightarrow$ Open Library chaining, full HTTP adapter chain correlation, and strict rejection on work ID, title, or publication year mismatch.
- **Live end-to-end verification (manual acceptance):**
    - Verified live calls to Wikidata (`Q677` and `Q20124`) and Open Library (`/works/OL515051W.json` and `/search.json?q=key%3A%2Fworks%2FOL515051W`) and verified both `element-record` and `archive-record` prompts and answer submissions through a running EscapeHub instance.