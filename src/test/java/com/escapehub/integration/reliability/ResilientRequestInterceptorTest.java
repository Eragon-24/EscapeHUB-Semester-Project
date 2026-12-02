package com.escapehub.integration.reliability;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withException;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import java.io.IOException;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicLong;
import javax.net.ssl.SSLHandshakeException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

/** AC-02, AC-03, AC-07, AC-08, AC-10 and AC-11: the retry, throttling and logging policy, without real waiting. */
class ResilientRequestInterceptorTest {

    private static final String URL = "https://api.example/records/1.json";

    private final AtomicLong clock = new AtomicLong();
    private final List<Duration> sleeps = new ArrayList<>();
    private final Sleeper sleeper = duration -> {
        sleeps.add(duration);
        clock.addAndGet(duration.toNanos());
    };
    private final ListAppender<ILoggingEvent> logs = new ListAppender<>();
    private final Logger interceptorLogger = (Logger) LoggerFactory.getLogger(ResilientRequestInterceptor.class);

    @BeforeEach
    void captureLogs() {
        logs.start();
        interceptorLogger.addAppender(logs);
        interceptorLogger.setLevel(Level.DEBUG);
    }

    @AfterEach
    void releaseLogs() {
        interceptorLogger.detachAppender(logs);
        logs.stop();
    }

    private static ExternalApiProperties policy(final int attempts, final Duration deadline) {
        return new ExternalApiProperties(Duration.ofSeconds(1), Duration.ofSeconds(1), deadline, attempts,
                Duration.ofMillis(100), Duration.ofSeconds(1), Duration.ZERO, Duration.ZERO);
    }

    private MockRestServiceServer serverFor(final RestClient.Builder builder) {
        return MockRestServiceServer.bindTo(builder).build();
    }

    private RestClient.Builder builder(final ExternalApiProperties policy) {
        final RequestThrottle throttle = new RequestThrottle(
                policy.minRequestInterval(), policy.maxThrottleWait(), clock::get, sleeper);
        return RestClient.builder()
                .requestInterceptor(new ResilientRequestInterceptor(policy, throttle, sleeper, clock::get));
    }

    private static String get(final RestClient client) {
        return client.get().uri(URL).retrieve().body(String.class);
    }

    @Test
    void aTemporaryServerErrorIsRetriedAndTheRetrySucceeds() {
        final RestClient.Builder builder = builder(policy(3, Duration.ofSeconds(10)));
        final MockRestServiceServer server = serverFor(builder);
        server.expect(requestTo(URL)).andRespond(withStatus(HttpStatus.SERVICE_UNAVAILABLE));
        server.expect(requestTo(URL)).andRespond(withSuccess("ok", MediaType.TEXT_PLAIN));

        assertEquals("ok", get(builder.build()));

        assertEquals(List.of(Duration.ofMillis(100)), sleeps);
        server.verify();
    }

    @Test
    void theRetryDelayDoublesButStaysCapped() {
        final RestClient.Builder builder = builder(policy(5, Duration.ofSeconds(60)));
        final MockRestServiceServer server = serverFor(builder);
        for (int i = 0; i < 4; i++) {
            server.expect(requestTo(URL)).andRespond(withStatus(HttpStatus.BAD_GATEWAY));
        }
        server.expect(requestTo(URL)).andRespond(withSuccess("ok", MediaType.TEXT_PLAIN));

        assertEquals("ok", get(builder.build()));

        assertEquals(List.of(Duration.ofMillis(100), Duration.ofMillis(200), Duration.ofMillis(400),
                Duration.ofMillis(800)), sleeps);
        server.verify();
    }

    @Test
    void retriesAreBoundedAndTheLastFailureIsReported() {
        final RestClient.Builder builder = builder(policy(3, Duration.ofSeconds(10)));
        final MockRestServiceServer server = serverFor(builder);
        for (int i = 0; i < 3; i++) {
            server.expect(requestTo(URL)).andRespond(withStatus(HttpStatus.SERVICE_UNAVAILABLE));
        }
        final RestClient client = builder.build();

        final RestClientResponseException failure = assertThrows(RestClientResponseException.class, () -> get(client));

        assertEquals(503, failure.getStatusCode().value());
        assertEquals(2, sleeps.size());
        server.verify();
    }

    @Test
    void aRetryAfterHeaderIsHonouredButCappedByThePolicy() {
        final RestClient.Builder builder = builder(policy(3, Duration.ofSeconds(60)));
        final MockRestServiceServer server = serverFor(builder);
        server.expect(requestTo(URL)).andRespond(
                withStatus(HttpStatus.TOO_MANY_REQUESTS).header("Retry-After", "30"));
        server.expect(requestTo(URL)).andRespond(
                withStatus(HttpStatus.TOO_MANY_REQUESTS).header("Retry-After", "0"));
        server.expect(requestTo(URL)).andRespond(withSuccess("ok", MediaType.TEXT_PLAIN));

        assertEquals("ok", get(builder.build()));

        assertEquals(List.of(Duration.ofSeconds(1), Duration.ZERO), sleeps);
    }

    @Test
    void aRetryAfterHeaderThatIsNotANumberFallsBackToTheBackoff() {
        final RestClient.Builder builder = builder(policy(2, Duration.ofSeconds(60)));
        final MockRestServiceServer server = serverFor(builder);
        server.expect(requestTo(URL)).andRespond(withStatus(HttpStatus.TOO_MANY_REQUESTS)
                .header("Retry-After", "Wed, 21 Oct 2026 07:28:00 GMT"));
        server.expect(requestTo(URL)).andRespond(withSuccess("ok", MediaType.TEXT_PLAIN));

        assertEquals("ok", get(builder.build()));

        assertEquals(List.of(Duration.ofMillis(100)), sleeps);
    }

    @Test
    void statusesThatWouldRepeatAreNotRetried() {
        for (final HttpStatus status : List.of(HttpStatus.NOT_FOUND, HttpStatus.BAD_REQUEST,
                HttpStatus.FORBIDDEN, HttpStatus.INTERNAL_SERVER_ERROR)) {
            final RestClient.Builder builder = builder(policy(3, Duration.ofSeconds(10)));
            final MockRestServiceServer server = serverFor(builder);
            server.expect(requestTo(URL)).andRespond(withStatus(status));
            final RestClient client = builder.build();

            final RestClientResponseException failure =
                    assertThrows(RestClientResponseException.class, () -> get(client));

            assertEquals(status.value(), failure.getStatusCode().value());
            server.verify();
        }
        assertTrue(sleeps.isEmpty());
    }

    @Test
    void aConnectionFailureIsRetried() {
        final RestClient.Builder builder = builder(policy(3, Duration.ofSeconds(10)));
        final MockRestServiceServer server = serverFor(builder);
        server.expect(requestTo(URL)).andRespond(withException(new IOException("connection reset")));
        server.expect(requestTo(URL)).andRespond(withSuccess("ok", MediaType.TEXT_PLAIN));

        assertEquals("ok", get(builder.build()));

        assertEquals(1, sleeps.size());
        server.verify();
    }

    @Test
    void aPersistentConnectionFailureIsReportedAfterTheLastAttempt() {
        final RestClient.Builder builder = builder(policy(2, Duration.ofSeconds(10)));
        final MockRestServiceServer server = serverFor(builder);
        server.expect(requestTo(URL)).andRespond(withException(new IOException("connection reset")));
        server.expect(requestTo(URL)).andRespond(withException(new IOException("connection reset")));
        final RestClient client = builder.build();

        assertThrows(ResourceAccessException.class, () -> get(client));

        server.verify();
    }

    @Test
    void aTlsFailureIsNotRetried() {
        final RestClient.Builder builder = builder(policy(3, Duration.ofSeconds(10)));
        final MockRestServiceServer server = serverFor(builder);
        server.expect(requestTo(URL)).andRespond(withException(new SSLHandshakeException("bad certificate")));
        final RestClient client = builder.build();

        assertThrows(ResourceAccessException.class, () -> get(client));

        assertTrue(sleeps.isEmpty());
        server.verify();
    }

    @Test
    void retryingStopsWhenTheTotalDeadlineWouldBeExceeded() {
        final RestClient.Builder builder = builder(policy(5, Duration.ofMillis(250)));
        final MockRestServiceServer server = serverFor(builder);
        server.expect(requestTo(URL)).andRespond(withStatus(HttpStatus.SERVICE_UNAVAILABLE));
        server.expect(requestTo(URL)).andRespond(withStatus(HttpStatus.SERVICE_UNAVAILABLE));
        final RestClient client = builder.build();

        assertThrows(RestClientResponseException.class, () -> get(client));

        assertEquals(List.of(Duration.ofMillis(100)), sleeps);
        server.verify();
    }

    @Test
    void everyAttemptIsLimitedToTheTimeThatIsLeftOfTheTotalDeadline() {
        final RestClient.Builder builder = builder(policy(3, Duration.ofSeconds(1)));
        final MockRestServiceServer server = serverFor(builder);
        final List<Duration> allowed = new ArrayList<>();
        for (int i = 0; i < 3; i++) {
            server.expect(requestTo(URL)).andRespond(request -> {
                allowed.add(AttemptTimeout.current());
                return withStatus(HttpStatus.SERVICE_UNAVAILABLE).createResponse(request);
            });
        }
        final RestClient client = builder.build();

        assertThrows(RestClientResponseException.class, () -> get(client));

        assertEquals(List.of(Duration.ofMillis(1000), Duration.ofMillis(900), Duration.ofMillis(700)), allowed);
        assertEquals(null, AttemptTimeout.current());
        server.verify();
    }

    @Test
    void theRateLimitNeverWaitsBeyondTheTotalDeadline() {
        final ExternalApiProperties tight = new ExternalApiProperties(Duration.ofSeconds(1), Duration.ofSeconds(1),
                Duration.ofMillis(500), 3, Duration.ofMillis(100), Duration.ofSeconds(1),
                Duration.ofSeconds(1), Duration.ofSeconds(2));
        final RestClient.Builder builder = builder(tight);
        final MockRestServiceServer server = serverFor(builder);
        server.expect(requestTo(URL)).andRespond(withSuccess("ok", MediaType.TEXT_PLAIN));
        final RestClient client = builder.build();

        assertEquals("ok", get(client));
        final ResourceAccessException late = assertThrows(ResourceAccessException.class, () -> get(client));

        assertInstanceOf(ThrottledException.class, late.getCause());
        assertTrue(sleeps.isEmpty(), "the rate limit must not wait when that would outlast the deadline");
        server.verify();
    }

    @Test
    void onlyGetRequestsAreRetried() {
        final RestClient.Builder builder = builder(policy(3, Duration.ofSeconds(10)));
        final MockRestServiceServer server = serverFor(builder);
        server.expect(method(HttpMethod.POST)).andRespond(withStatus(HttpStatus.SERVICE_UNAVAILABLE));
        final RestClient client = builder.build();

        assertThrows(RestClientResponseException.class,
                () -> client.post().uri(URL).body("data").retrieve().toBodilessEntity());

        assertTrue(sleeps.isEmpty());
        server.verify();
    }

    @Test
    void aRequestThatExceedsTheRateLimitIsRejectedWithoutBeingSent() {
        final ExternalApiProperties limited = new ExternalApiProperties(Duration.ofSeconds(1),
                Duration.ofSeconds(1), Duration.ofSeconds(10), 3, Duration.ofMillis(100), Duration.ofSeconds(1),
                Duration.ofSeconds(1), Duration.ZERO);
        final RestClient.Builder builder = builder(limited);
        final MockRestServiceServer server = serverFor(builder);
        server.expect(requestTo(URL)).andRespond(withSuccess("ok", MediaType.TEXT_PLAIN));
        final RestClient client = builder.build();

        assertEquals("ok", get(client));
        final ResourceAccessException rejected = assertThrows(ResourceAccessException.class, () -> get(client));

        assertInstanceOf(ThrottledException.class, rejected.getCause());
        server.verify();
    }

    @Test
    void logsNameTheHostAndTheOutcomeButNeverUrlsHeadersOrPayloads() {
        final RestClient.Builder builder = builder(policy(2, Duration.ofSeconds(10)));
        final MockRestServiceServer server = serverFor(builder);
        server.expect(requestTo("https://api.example/private/records?token=SECRET-TOKEN"))
                .andRespond(withStatus(HttpStatus.SERVICE_UNAVAILABLE).body("SECRET-BODY"));
        server.expect(requestTo("https://api.example/private/records?token=SECRET-TOKEN"))
                .andRespond(withStatus(HttpStatus.SERVICE_UNAVAILABLE).body("SECRET-BODY"));
        final RestClient client = builder.build();

        assertThrows(RestClientResponseException.class, () -> client.get()
                .uri("https://api.example/private/records?token={t}", "SECRET-TOKEN")
                .header("Authorization", "Bearer SECRET-HEADER")
                .retrieve().body(String.class));

        final List<String> lines = logs.list.stream().map(ILoggingEvent::getFormattedMessage).toList();
        assertFalse(lines.isEmpty());
        assertTrue(lines.stream().anyMatch(line -> line.contains("api.example") && line.contains("503")));
        assertTrue(lines.stream().noneMatch(line -> line.contains("SECRET") || line.contains("private")
                || line.contains("token") || line.contains("Bearer")));
        assertTrue(logs.list.stream().allMatch(event -> event.getThrowableProxy() == null));
    }
}
