package com.escapehub.integration.reliability;

import java.io.IOException;
import java.io.InterruptedIOException;
import java.net.SocketTimeoutException;
import java.net.http.HttpTimeoutException;
import java.time.Duration;
import java.util.Set;
import java.util.function.LongSupplier;
import javax.net.ssl.SSLException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpRequest;
import org.springframework.http.client.ClientHttpRequestExecution;
import org.springframework.http.client.ClientHttpRequestInterceptor;
import org.springframework.http.client.ClientHttpResponse;

/**
 * US-034: applies the reliability policy to every outgoing request at the HTTP boundary.
 *
 * <ul>
 *   <li>Every attempt first waits for its turn in the {@link RequestThrottle}.</li>
 *   <li>Only idempotent {@code GET} requests are retried, at most {@code maxAttempts} times in total, with an
 *       exponential, capped delay and never beyond the total deadline.</li>
 *   <li>Retried: connection failures and timeouts, {@code 429}, {@code 502}, {@code 503}, {@code 504}.</li>
 *   <li>Not retried: other statuses (a {@code 404} or {@code 500} would repeat), TLS failures, interruptions and
 *       invalid payloads, because asking again cannot fix them.</li>
 * </ul>
 *
 * <p>Logs name the host, attempt, outcome and duration only. URLs, headers and bodies are never logged.
 */
public final class ResilientRequestInterceptor implements ClientHttpRequestInterceptor {

    private static final Logger LOG = LoggerFactory.getLogger(ResilientRequestInterceptor.class);
    private static final Set<Integer> RETRYABLE_STATUSES = Set.of(429, 502, 503, 504);
    private static final long NANOS_PER_MILLI = 1_000_000L;
    private static final int MAX_BACKOFF_SHIFT = 10;

    private final ExternalApiProperties policy;
    private final RequestThrottle throttle;
    private final Sleeper sleeper;
    private final LongSupplier nanoClock;

    /**
     * Creates the interceptor.
     *
     * @param policy the bounded policy
     * @param throttle the per-host rate limit
     * @param sleeper how to wait between attempts
     * @param nanoClock the monotonic clock, in nanoseconds
     */
    public ResilientRequestInterceptor(
            final ExternalApiProperties policy,
            final RequestThrottle throttle,
            final Sleeper sleeper,
            final LongSupplier nanoClock) {
        this.policy = policy;
        this.throttle = throttle;
        this.sleeper = sleeper;
        this.nanoClock = nanoClock;
    }

    @Override
    public ClientHttpResponse intercept(
            final HttpRequest request, final byte[] body, final ClientHttpRequestExecution execution)
            throws IOException {
        final String host = String.valueOf(request.getURI().getHost());
        final int maxAttempts = HttpMethod.GET.equals(request.getMethod()) ? policy.maxAttempts() : 1;
        final long started = nanoClock.getAsLong();
        final long deadline = started + policy.totalDeadline().toNanos();
        for (int attempt = 1;; attempt++) {
            acquireTurn(host, deadline);
            final Duration left = Duration.ofNanos(deadline - nanoClock.getAsLong());
            if (left.isZero() || left.isNegative()) {
                LOG.warn("External request failed: host={} attempt={}/{} outcome=DeadlineExceeded elapsedMs={}",
                        host, attempt, maxAttempts, elapsedMillis(started));
                throw new HttpTimeoutException("The total deadline of the external request was exceeded");
            }
            final ClientHttpResponse response;
            try {
                response = executeWithin(left, request, body, execution);
            } catch (final IOException failure) {
                final Duration delay = backoff(attempt);
                if (!isRetryable(failure) || attempt >= maxAttempts || !fitsDeadline(deadline, delay)) {
                    LOG.warn("External request failed: host={} attempt={}/{} outcome={} elapsedMs={}",
                            host, attempt, maxAttempts, failure.getClass().getSimpleName(),
                            elapsedMillis(started));
                    throw failure;
                }
                LOG.warn("External request will be retried: host={} attempt={}/{} outcome={} delayMs={}",
                        host, attempt, maxAttempts, failure.getClass().getSimpleName(), delay.toMillis());
                pause(delay);
                continue;
            }
            final int status = response.getStatusCode().value();
            if (!RETRYABLE_STATUSES.contains(status)) {
                LOG.debug("External request completed: host={} attempt={}/{} status={} elapsedMs={}",
                        host, attempt, maxAttempts, status, elapsedMillis(started));
                return response;
            }
            final Duration delay = delayFor(response, attempt);
            if (attempt >= maxAttempts || !fitsDeadline(deadline, delay)) {
                LOG.warn("External request failed: host={} attempt={}/{} status={} elapsedMs={}",
                        host, attempt, maxAttempts, status, elapsedMillis(started));
                return response;
            }
            LOG.warn("External request will be retried: host={} attempt={}/{} status={} delayMs={}",
                    host, attempt, maxAttempts, status, delay.toMillis());
            response.close();
            pause(delay);
        }
    }

    /**
     * Runs one attempt that may use at most the time left of the total deadline, so that a request that has already
     * started cannot outlast it.
     */
    private static ClientHttpResponse executeWithin(
            final Duration left,
            final HttpRequest request,
            final byte[] body,
            final ClientHttpRequestExecution execution) throws IOException {
        AttemptTimeout.set(left);
        try {
            return execution.execute(request, body);
        } finally {
            AttemptTimeout.clear();
        }
    }

    /** Waits for the rate limit, but never beyond the total deadline of the logical request. */
    private void acquireTurn(final String host, final long deadline) throws IOException {
        final Duration left = Duration.ofNanos(deadline - nanoClock.getAsLong());
        if (left.isZero() || left.isNegative()) {
            LOG.warn("External request failed: host={} outcome=DeadlineExceeded before waiting for the rate limit",
                    host);
            throw new HttpTimeoutException("The total deadline of the external request was exceeded");
        }
        try {
            throttle.acquire(host, left);
        } catch (final ThrottledException exception) {
            LOG.warn("External request rejected by the rate limit: host={}", host);
            throw exception;
        } catch (final InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new InterruptedIOException("Interrupted while waiting for the rate limit");
        }
    }

    private void pause(final Duration delay) throws IOException {
        try {
            sleeper.sleep(delay);
        } catch (final InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new InterruptedIOException("Interrupted while waiting to retry");
        }
    }

    private boolean fitsDeadline(final long deadline, final Duration delay) {
        return nanoClock.getAsLong() + delay.toNanos() < deadline;
    }

    private long elapsedMillis(final long since) {
        return (nanoClock.getAsLong() - since) / NANOS_PER_MILLI;
    }

    private Duration backoff(final int attempt) {
        final long factor = 1L << Math.min(attempt - 1, MAX_BACKOFF_SHIFT);
        final Duration delay = policy.retryInitialDelay().multipliedBy(factor);
        return delay.compareTo(policy.retryMaxDelay()) > 0 ? policy.retryMaxDelay() : delay;
    }

    /** Honours a numeric {@code Retry-After} header, capped by the policy; otherwise uses the backoff. */
    private Duration delayFor(final ClientHttpResponse response, final int attempt) {
        final String retryAfter = response.getHeaders().getFirst("Retry-After");
        if (retryAfter != null) {
            try {
                final long seconds = Long.parseLong(retryAfter.trim());
                if (seconds >= 0) {
                    final Duration requested = Duration.ofSeconds(seconds);
                    return requested.compareTo(policy.retryMaxDelay()) > 0 ? policy.retryMaxDelay() : requested;
                }
            } catch (final NumberFormatException ignored) {
                // A date or garbage value: fall back to the exponential backoff below.
            }
        }
        return backoff(attempt);
    }

    private static boolean isRetryable(final IOException failure) {
        if (Thread.currentThread().isInterrupted() || failure instanceof SSLException) {
            return false;
        }
        if (failure instanceof InterruptedIOException) {
            return failure instanceof SocketTimeoutException;
        }
        return true;
    }
}
