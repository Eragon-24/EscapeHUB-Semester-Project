# US-034: External API reliability and failure handling

One policy protects both integrations: Wikidata (US-032) and the Wikidata + Open Library correlation (US-033). It lives at the integration boundary (`com.escapehub.integration.reliability`), so controllers and puzzle logic contain no timeout, retry or error-mapping code.

## How a request is protected

```text
puzzle prompt / answer
   -> PuzzleFactProvider  (ResilientPuzzleFactProvider: the safety net)
        -> Wikidata / Open Library adapter  (validates and maps the payload)
             -> RestClient (ResilientRequestInterceptor: throttle, retry, deadline, logs)
                  -> JDK HttpClient (connect and read timeouts)
```

`ExternalApiConfiguration` builds the one `RestClient.Builder` that every adapter receives. A new integration that uses this builder gets the whole policy without extra code.

## Decisions

| Topic | Decision | Why |
| --- | --- | --- |
| Connect timeout (AC-01) | 2 s per attempt | A reachable provider accepts a connection almost at once; a longer wait means it is down. |
| Read timeout (AC-01) | 5 s per attempt | A Wikidata entity document is a single small JSON file; players should not wait longer for a puzzle. |
| Total deadline (AC-01) | 10 s per logical request | Upper bound for attempts, waiting and delays together. Every attempt gets only the time that is left (`min(read timeout, time left)`), so an attempt that has already started cannot outlast the deadline; this includes the connection, the wait for the response and the reading of the body. No retry starts if its delay would not fit, and no attempt starts once the deadline is used up (for example by waiting for the rate limit). |
| Retries (AC-07) | At most 3 attempts (2 retries), only for `GET` | Bounded and short. The count is limited to 1-5 by validation, so it can never be unbounded. |
| Retry delay | 300 ms, doubling (300 ms, 600 ms), capped at 2 s | Exponential back-off is what Wikimedia asks for after a rate-limit answer. |
| `Retry-After` | Honoured when numeric, capped at 2 s; a larger value ends the retrying | A provider asking for a long pause is not worth blocking a player for. |
| Rate limit (AC-08) | At least 1 s between two requests to the same host; a request that would wait more than 2 s is rejected without being sent | Open Library allows 1 request per second without identification, and the Wikimedia API etiquette asks for serial, non-aggressive requests. One second keeps us inside the stricter limit. The interval also holds for concurrent requests: a caller first reserves a place in the queue of its host, and after waiting it is granted permission only if the previous grant is at least one interval old, checked and recorded in one locked step. Threads that wake up late or in a different order therefore cannot be released closer together than the interval. Waiting for the rate limit counts against the total deadline: a caller never waits longer than the time it has left and is rejected at once instead. |
| User-Agent (AC-09) | The configured, descriptive `User-Agent` is sent on every request | Wikimedia can block clients without a descriptive one. See the note below. |

The rate limit also applies to retries, so in practice the pause before a retry is the larger of the back-off delay and the 1 s interval. An unreachable provider therefore costs a player about 2 to 3 seconds before the controlled answer appears (measured in a real run, see below).

### When retrying is appropriate, and when it is not (AC-07)

| Failure | Retried? | Reason |
| --- | --- | --- |
| Connection failure, connection reset, timeout | Yes | Usually temporary. |
| `429`, `502`, `503`, `504` | Yes | The provider says it is overloaded or temporarily unavailable. |
| Other statuses, such as `400`, `403`, `404`, `500` | **No** | The same request would fail the same way, and retrying only adds load. |
| TLS or certificate failure | **No** | It cannot fix itself. |
| Malformed, empty, wrong-type or incomplete payload | **No** | The answer arrived; asking again returns the same data. The adapter rejects it. |
| Request rejected by our own rate limit | **No** | Retrying would only repeat the rejection. |
| `POST` and other non-`GET` methods | **No** | They are not guaranteed to be safe to repeat. None are used today. |

## Failure mapping (AC-02 to AC-06)

Every failure ends as one application outcome, `PuzzleFactUnavailableException`. The controller turns it into HTTP `503` with the fixed player-safe message "The external laboratory record is temporarily unavailable. Please try again." Players never receive the provider's status line, body, URL, stack trace or timeout details. In the puzzle list the same message replaces the prompt of the affected puzzle, and the other puzzles keep working.

- `ResilientPuzzleFactProvider` also converts any unexpected runtime error inside an adapter, so no raw exception can leave the integration layer.
- **No fallback and no invented data (AC-05).** If the fact cannot be verified, the answer is never judged. `SubmitPuzzleAnswerService` reads the fact before it changes anything, so an exception ends the request with nothing written. This is proved by `ExternalFailureKeepsGameStateTest`: after an outage, a network failure, a malformed answer and an adapter bug, the shared state, the version, the active stages, the exit and the published events are all unchanged (AC-06). After the provider recovers, the same puzzle can be solved normally.

## Logging (AC-10)

Log lines contain the host (or the source name), the attempt number, the status or the exception class, and the elapsed time, for example:

```text
External request will be retried: host=www.wikidata.org attempt=1/3 status=503 delayMs=300
External lookup failed: source=wikidata kind=unsuccessful-response status=404
```

They never contain URLs, query strings, headers, response bodies, credentials or stack traces. Messages of our own validation (such as "response is missing a required field") are logged because they contain no provider data. `ResilientRequestInterceptorTest` checks that a secret in the URL, a header and a body does not appear in the logs.

## Configuration

Defaults are in `application.yml` under `escapehub.integrations.reliability`. The most useful values can be overridden by environment variables:

| Environment variable | Default |
| --- | --- |
| `EXTERNAL_API_CONNECT_TIMEOUT` | `2s` |
| `EXTERNAL_API_READ_TIMEOUT` | `5s` |
| `EXTERNAL_API_TOTAL_DEADLINE` | `10s` |
| `EXTERNAL_API_MAX_ATTEMPTS` | `3` |
| `EXTERNAL_API_MIN_REQUEST_INTERVAL` | `1s` |

Zero, negative or missing durations and attempt counts outside 1-5 are rejected at start-up.

## Tests (AC-11, AC-12)

None of the tests calls a public service.

| Test class | What it proves |
| --- | --- |
| `ExternalApiFailureSimulationTest` | A local stub server and the real HTTP client: success, slow provider (timeout), unreachable provider, outage then recovery, persistent outage, `404` with a secret-looking body, malformed JSON, wrong content type, empty body, incomplete record, rate limit, rate limit that must not outlast the deadline, 6 concurrent threads whose requests are recorded as they arrive at the server and must be at least one interval apart, `User-Agent`. |
| `ResilientRequestInterceptorTest` | Retry count, back-off, `Retry-After`, cap, non-retried statuses and TLS errors, deadline, `GET` only, rate-limit rejection, no secrets in logs. |
| `RequestThrottleTest`, `ExternalApiPropertiesTest` | The throttle, including 8 threads that ask at the same time and never get two grants closer than the interval, and the validation of the finite limits. |
| `ResilientPuzzleFactProviderTest` | Only a validated fact or the controlled exception leaves the integration layer. |
| `ExternalFailureKeepsGameStateTest` | A failed lookup cannot solve a puzzle or change shared state. |
| `ExternalApiWiringTest` | The real application context applies the policy to the adapters. |

## Limits and notes

- The total deadline bounds the whole logical request, including retries, waiting and body reading. The tests prove it with a provider that never answers, a provider that stalls in the middle of the body, and a provider that keeps answering `503` slowly, all with a read timeout (5 s) much longer than the deadline.
- The interval is enforced at the moment a request is handed to the HTTP client. A thread that the operating system pauses right after that moment could still send later than its permission; the effect is bounded by the scheduling delay and cannot make requests arrive faster than allowed on average. `ExternalApiFailureSimulationTest` therefore also measures the real arrival times of concurrent requests at a local HTTP server (with a 40 ms tolerance for loopback timing jitter).
- There is no circuit breaker. Because attempts, delays and the per-host interval are all bounded, a provider that stays down costs a player at most about the total deadline per request. A caching or snapshot policy that reduces the number of calls belongs to US-035.
- The rate limit is kept in memory per application instance. With several instances the effective rate is the sum of the instances.
- The default `User-Agent` names the project and its repository URL. Wikimedia recommends a contact address (an email or a page) and the word "bot", and Open Library asks for an email for its higher limit. Set `WIKIDATA_USER_AGENT` and `OPEN_LIBRARY_USER_AGENT` to a value with a real team contact before a public deployment; the contact is deliberately not committed to this repository.

Sources: [Wikimedia User-Agent policy](https://foundation.wikimedia.org/wiki/Policy:Wikimedia_Foundation_User-Agent_Policy), [MediaWiki API etiquette](https://www.mediawiki.org/wiki/API:Etiquette), [Open Library API](https://openlibrary.org/developers/api).
