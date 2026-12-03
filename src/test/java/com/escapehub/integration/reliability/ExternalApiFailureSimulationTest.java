package com.escapehub.integration.reliability;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.escapehub.integration.wikidata.WikidataElementFactProvider;
import com.escapehub.integration.wikidata.WikidataProperties;
import com.escapehub.puzzle.application.PuzzleFact;
import com.escapehub.puzzle.application.PuzzleFactUnavailableException;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * AC-01 to AC-12 against a real HTTP client: a local stub server plays a slow, broken or throttling provider, so
 * the tests need no public service. The adapter and the real client configuration are used unchanged.
 */
class ExternalApiFailureSimulationTest {

    private static final String USER_AGENT = "EscapeHub-test/0.7 (https://example.org/escapehub)";

    private HttpServer server;
    private ExecutorService executor;
    private final AtomicInteger hits = new AtomicInteger();
    private final List<String> userAgents = new CopyOnWriteArrayList<>();
    private final List<Long> arrivals = new CopyOnWriteArrayList<>();
    private volatile Responder responder = exchange -> respond(exchange, 200, "application/json", validEntity());

    /** Decides how the stub provider answers one request; the request number starts at 1. */
    @FunctionalInterface
    private interface Responder {
        void answer(HttpExchange exchange) throws Exception;
    }

    @BeforeEach
    void startProvider() throws IOException {
        executor = Executors.newCachedThreadPool();
        server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        server.setExecutor(executor);
        server.createContext("/", exchange -> {
            arrivals.add(System.nanoTime());
            hits.incrementAndGet();
            userAgents.add(String.valueOf(exchange.getRequestHeaders().getFirst("User-Agent")));
            try {
                responder.answer(exchange);
            } catch (final Exception failure) {
                exchange.close();
            }
        });
        server.start();
    }

    @AfterEach
    void stopProvider() {
        server.stop(0);
        executor.shutdownNow();
    }

    private static ExternalApiProperties fastPolicy(final int attempts, final Duration minInterval) {
        return new ExternalApiProperties(Duration.ofMillis(300), Duration.ofMillis(300), Duration.ofSeconds(5),
                attempts, Duration.ofMillis(20), Duration.ofMillis(50), minInterval, Duration.ZERO);
    }

    /** A long read timeout, so that only the total deadline can stop a stalled provider in time. */
    private static ExternalApiProperties deadlinePolicy(final int attempts, final Duration deadline) {
        return new ExternalApiProperties(Duration.ofSeconds(2), Duration.ofSeconds(5), deadline,
                attempts, Duration.ofMillis(20), Duration.ofMillis(50), Duration.ZERO, Duration.ZERO);
    }

    private WikidataElementFactProvider providerFor(final String baseUrl, final ExternalApiProperties policy) {
        final WikidataProperties.FactPuzzle puzzle = new WikidataProperties.FactPuzzle("Q677", "en", "P246",
                "P1086", "atomic number", WikidataProperties.AnswerType.POSITIVE_INTEGER,
                "The record identifies {label} ({clue}). Enter its {answerLabel}.");
        final WikidataProperties properties = new WikidataProperties(
                baseUrl + "/entity/{itemId}.json", USER_AGENT, Map.of("element-record", puzzle));
        return new WikidataElementFactProvider(
                new ExternalApiConfiguration().externalApiRestClientBuilder(policy), properties);
    }

    private WikidataElementFactProvider provider(final ExternalApiProperties policy) {
        return providerFor("http://127.0.0.1:" + server.getAddress().getPort(), policy);
    }

    private static void respond(
            final HttpExchange exchange, final int status, final String type, final String body)
            throws IOException {
        final byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().add("Content-Type", type);
        exchange.sendResponseHeaders(status, bytes.length == 0 ? -1 : bytes.length);
        if (bytes.length > 0) {
            try (OutputStream out = exchange.getResponseBody()) {
                out.write(bytes);
            }
        }
        exchange.close();
    }

    private PuzzleFactUnavailableException assertUnavailable(final WikidataElementFactProvider provider) {
        return assertThrows(PuzzleFactUnavailableException.class, () -> provider.findByPuzzleId("element-record"));
    }

    @Test
    void aHealthyProviderAnswersOnceAndIsIdentifiedByItsUserAgent() {
        final PuzzleFact fact = provider(fastPolicy(2, Duration.ZERO)).findByPuzzleId("element-record")
                .orElseThrow();

        assertEquals("26", fact.answer());
        assertEquals(1, hits.get());
        assertEquals(List.of(USER_AGENT), userAgents);
    }

    @Test
    void aProviderThatRespondsTooSlowlyTimesOutIsRetriedOnceAndThenReportedAsUnavailable() {
        responder = exchange -> {
            Thread.sleep(1500);
            respond(exchange, 200, "application/json", validEntity());
        };
        final WikidataElementFactProvider provider = provider(fastPolicy(2, Duration.ZERO));

        final long started = System.nanoTime();
        assertUnavailable(provider);
        final Duration elapsed = Duration.ofNanos(System.nanoTime() - started);

        assertEquals(2, hits.get());
        assertTrue(elapsed.compareTo(Duration.ofSeconds(4)) < 0, "must not wait for the slow provider: " + elapsed);
    }

    @Test
    void aProviderThatNeverAnswersCannotKeepTheRequestLongerThanTheTotalDeadline() {
        responder = exchange -> {
            Thread.sleep(4000);
            respond(exchange, 200, "application/json", validEntity());
        };
        final WikidataElementFactProvider provider = provider(deadlinePolicy(3, Duration.ofMillis(600)));

        final long started = System.nanoTime();
        assertUnavailable(provider);
        final Duration elapsed = Duration.ofNanos(System.nanoTime() - started);

        assertTrue(elapsed.compareTo(Duration.ofMillis(1800)) < 0,
                "the 5 s read timeout must not outlast the 600 ms total deadline: " + elapsed);
    }

    @Test
    void aProviderThatStallsWhileSendingTheBodyIsCutOffAtTheTotalDeadline() {
        responder = exchange -> {
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, 0);
            exchange.getResponseBody().write("{\"entities\":".getBytes(StandardCharsets.UTF_8));
            exchange.getResponseBody().flush();
            Thread.sleep(4000);
            exchange.close();
        };
        final WikidataElementFactProvider provider = provider(deadlinePolicy(1, Duration.ofMillis(600)));

        final long started = System.nanoTime();
        assertUnavailable(provider);
        final Duration elapsed = Duration.ofNanos(System.nanoTime() - started);

        assertTrue(elapsed.compareTo(Duration.ofMillis(1800)) < 0,
                "a stalled body must be cut off at the total deadline: " + elapsed);
    }

    @Test
    void retriesTogetherStayWithinTheTotalDeadline() {
        responder = exchange -> {
            Thread.sleep(300);
            respond(exchange, 503, "text/plain", "busy");
        };
        final WikidataElementFactProvider provider = provider(deadlinePolicy(5, Duration.ofMillis(1000)));

        final long started = System.nanoTime();
        assertUnavailable(provider);
        final Duration elapsed = Duration.ofNanos(System.nanoTime() - started);

        assertTrue(elapsed.compareTo(Duration.ofMillis(1800)) < 0,
                "all attempts together must stay within the 1 s total deadline: " + elapsed);
        assertTrue(hits.get() >= 2 && hits.get() <= 4, "unexpected number of attempts: " + hits.get());
    }

    @Test
    void theRateLimitDoesNotWaitBeyondTheTotalDeadline() {
        final ExternalApiProperties slowLimit = new ExternalApiProperties(Duration.ofSeconds(2),
                Duration.ofSeconds(5), Duration.ofMillis(600), 3, Duration.ofMillis(20), Duration.ofMillis(50),
                Duration.ofSeconds(5), Duration.ofSeconds(10));
        final WikidataElementFactProvider provider = provider(slowLimit);
        assertEquals("26", provider.findByPuzzleId("element-record").orElseThrow().answer());

        final long started = System.nanoTime();
        assertUnavailable(provider);
        final Duration elapsed = Duration.ofNanos(System.nanoTime() - started);

        assertTrue(elapsed.compareTo(Duration.ofMillis(300)) < 0,
                "the rate limit must reject at once instead of waiting 5 s for a 600 ms deadline: " + elapsed);
        assertEquals(1, hits.get());
    }

    @Test
    void concurrentRequestsReachTheProviderAtLeastOneIntervalApart() throws Exception {
        final Duration interval = Duration.ofMillis(200);
        final Duration jitter = Duration.ofMillis(40);
        final ExternalApiProperties limited = new ExternalApiProperties(Duration.ofSeconds(2),
                Duration.ofSeconds(5), Duration.ofSeconds(60), 1, Duration.ofMillis(20), Duration.ofMillis(50),
                interval, Duration.ofSeconds(30));
        final WikidataElementFactProvider provider = provider(limited);
        final int threads = 6;
        final int callsPerThread = 3;
        final java.util.concurrent.CountDownLatch go = new java.util.concurrent.CountDownLatch(1);
        final ExecutorService callers = Executors.newFixedThreadPool(threads);
        final long started = System.nanoTime();
        try {
            final List<java.util.concurrent.Future<String>> results = new java.util.ArrayList<>();
            for (int t = 0; t < threads; t++) {
                results.add(callers.submit(() -> {
                    go.await();
                    String last = null;
                    for (int i = 0; i < callsPerThread; i++) {
                        last = provider.findByPuzzleId("element-record").orElseThrow().answer();
                    }
                    return last;
                }));
            }
            go.countDown();
            for (final java.util.concurrent.Future<String> result : results) {
                assertEquals("26", result.get(60, java.util.concurrent.TimeUnit.SECONDS));
            }
        } finally {
            callers.shutdownNow();
        }
        final Duration elapsed = Duration.ofNanos(System.nanoTime() - started);

        final List<Long> seen = new java.util.ArrayList<>(arrivals);
        java.util.Collections.sort(seen);
        assertEquals(threads * callsPerThread, seen.size());
        for (int i = 1; i < seen.size(); i++) {
            final Duration gap = Duration.ofNanos(seen.get(i) - seen.get(i - 1));
            assertTrue(gap.compareTo(interval.minus(jitter)) >= 0,
                    "requests " + (i - 1) + " and " + i + " reached the provider only " + gap.toMillis()
                            + " ms apart");
        }
        assertTrue(elapsed.compareTo(interval.multipliedBy(seen.size() - 1L).minus(jitter)) >= 0,
                "all requests together took only " + elapsed.toMillis() + " ms");
    }

    @Test
    void aProviderThatIsNotReachableIsReportedAsUnavailableWithoutAnyRequest() throws IOException {
        final int closedPort;
        try (ServerSocket socket = new ServerSocket(0, 1, InetAddress.getLoopbackAddress())) {
            closedPort = socket.getLocalPort();
        }
        final WikidataElementFactProvider provider =
                providerFor("http://127.0.0.1:" + closedPort, fastPolicy(2, Duration.ZERO));

        assertUnavailable(provider);

        assertEquals(0, hits.get());
    }

    @Test
    void aTemporaryOutageIsRetriedAndTheRecoveredAnswerIsUsed() {
        responder = exchange -> {
            if (hits.get() == 1) {
                respond(exchange, 503, "text/plain", "maintenance");
            } else {
                respond(exchange, 200, "application/json", validEntity());
            }
        };

        final PuzzleFact fact = provider(fastPolicy(3, Duration.ZERO)).findByPuzzleId("element-record")
                .orElseThrow();

        assertEquals("26", fact.answer());
        assertEquals(2, hits.get());
    }

    @Test
    void aProviderThatStaysDownIsOnlyAskedAFixedNumberOfTimes() {
        responder = exchange -> respond(exchange, 503, "text/plain", "maintenance");

        assertUnavailable(provider(fastPolicy(3, Duration.ZERO)));

        assertEquals(3, hits.get());
    }

    @Test
    void anUnsuccessfulResponseIsNotRetriedAndItsBodyNeverReachesThePlayer() {
        responder = exchange -> respond(exchange, 404, "text/plain",
                "INTERNAL-STACK-TRACE at com.provider.Secret (db.internal:5432)");

        final PuzzleFactUnavailableException failure = assertUnavailable(provider(fastPolicy(3, Duration.ZERO)));

        assertEquals(1, hits.get());
        assertFalse(failure.getMessage().contains("INTERNAL"));
        assertFalse(failure.getMessage().contains("db.internal"));
    }

    @Test
    void aMalformedJsonPayloadIsRejectedAndNotRetried() {
        responder = exchange -> respond(exchange, 200, "application/json", "{\"entities\": {\"Q677\": ");

        assertUnavailable(provider(fastPolicy(3, Duration.ZERO)));

        assertEquals(1, hits.get());
    }

    @Test
    void aPayloadOfTheWrongTypeIsRejected() {
        responder = exchange -> respond(exchange, 200, "text/html", "<html><body>Captive portal</body></html>");

        assertUnavailable(provider(fastPolicy(3, Duration.ZERO)));
    }

    @Test
    void anEmptyBodyIsRejected() {
        responder = exchange -> respond(exchange, 200, "application/json", "");

        assertUnavailable(provider(fastPolicy(3, Duration.ZERO)));
    }

    @Test
    void anIncompleteRecordIsRejected() {
        responder = exchange -> respond(exchange, 200, "application/json",
                "{\"entities\":{\"Q677\":{\"labels\":{\"en\":{\"value\":\"Iron\"}}}}}");

        assertUnavailable(provider(fastPolicy(3, Duration.ZERO)));

        assertEquals(1, hits.get());
    }

    @Test
    void requestsAreRateLimitedAndTheExcessRequestIsNeverSent() {
        final WikidataElementFactProvider provider = provider(fastPolicy(3, Duration.ofMinutes(1)));

        assertEquals("26", provider.findByPuzzleId("element-record").orElseThrow().answer());
        final PuzzleFactUnavailableException rejected = assertUnavailable(provider);

        assertEquals(1, hits.get());
        assertInstanceOf(org.springframework.web.client.ResourceAccessException.class, rejected.getCause());
    }

    private static String validEntity() {
        return """
                {"entities":{"Q677":{
                  "labels":{"en":{"value":"Iron"}},
                  "claims":{
                    "P246":[{"mainsnak":{"datavalue":{"value":"Fe"}}}],
                    "P1086":[{"mainsnak":{"datavalue":{"value":{"amount":"+26"}}}}]
                  }}}}
                """;
    }
}
