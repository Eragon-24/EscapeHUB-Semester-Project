package com.escapehub.integration.reliability;

import java.time.Duration;

/**
 * Hands the time that is left of the total deadline from the {@link ResilientRequestInterceptor} to the request
 * factory, which creates the request on the same thread, so that no single attempt can outlast the deadline.
 */
final class AttemptTimeout {

    private static final ThreadLocal<Duration> LEFT = new ThreadLocal<>();

    private AttemptTimeout() {
    }

    /** Limits the attempt that is about to start on this thread. */
    static void set(final Duration left) {
        LEFT.set(left);
    }

    /** Removes the limit once the attempt has returned. */
    static void clear() {
        LEFT.remove();
    }

    /** The time left for the current attempt, or {@code null} when no deadline is being enforced. */
    static Duration current() {
        return LEFT.get();
    }
}
