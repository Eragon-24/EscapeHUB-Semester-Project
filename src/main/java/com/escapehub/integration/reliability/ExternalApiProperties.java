package com.escapehub.integration.reliability;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * The reliability policy of all external API calls (US-034). Every value is finite and bounded; the reasoning
 * behind the defaults is documented in {@code docs/integrations/US-034-EXTERNAL-API-RELIABILITY.md}.
 *
 * @param connectTimeout maximum time to establish a connection, per attempt
 * @param readTimeout maximum time to wait for the response, per attempt
 * @param totalDeadline maximum time for one logical request, including retries and waiting
 * @param maxAttempts maximum number of attempts for a retryable failure (1 means no retry)
 * @param retryInitialDelay delay before the first retry; it doubles for every further retry
 * @param retryMaxDelay upper bound of every retry delay, also applied to a {@code Retry-After} header
 * @param minRequestInterval minimum time between two requests to the same host
 * @param maxThrottleWait maximum time a request may wait for its turn before it is rejected
 */
@ConfigurationProperties(prefix = "escapehub.integrations.reliability")
public record ExternalApiProperties(
        @DefaultValue("2s") Duration connectTimeout,
        @DefaultValue("5s") Duration readTimeout,
        @DefaultValue("10s") Duration totalDeadline,
        @DefaultValue("3") int maxAttempts,
        @DefaultValue("300ms") Duration retryInitialDelay,
        @DefaultValue("2s") Duration retryMaxDelay,
        @DefaultValue("1s") Duration minRequestInterval,
        @DefaultValue("2s") Duration maxThrottleWait) {

    private static final int MAX_ALLOWED_ATTEMPTS = 5;

    /** Rejects missing, zero, negative or unbounded values so that no call can wait forever. */
    public ExternalApiProperties {
        requirePositive(connectTimeout, "connect timeout");
        requirePositive(readTimeout, "read timeout");
        requirePositive(totalDeadline, "total deadline");
        requirePositive(retryInitialDelay, "retry initial delay");
        requirePositive(retryMaxDelay, "retry max delay");
        requireNotNegative(minRequestInterval, "minimum request interval");
        requireNotNegative(maxThrottleWait, "maximum throttle wait");
        if (maxAttempts < 1 || maxAttempts > MAX_ALLOWED_ATTEMPTS) {
            throw new IllegalArgumentException("Max attempts must be between 1 and " + MAX_ALLOWED_ATTEMPTS);
        }
    }

    private static void requirePositive(final Duration value, final String name) {
        if (value == null || value.isZero() || value.isNegative()) {
            throw new IllegalArgumentException("The " + name + " must be a positive duration");
        }
    }

    private static void requireNotNegative(final Duration value, final String name) {
        if (value == null || value.isNegative()) {
            throw new IllegalArgumentException("The " + name + " must not be negative");
        }
    }
}
