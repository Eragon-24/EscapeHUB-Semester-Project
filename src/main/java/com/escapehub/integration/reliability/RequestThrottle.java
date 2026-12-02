package com.escapehub.integration.reliability;

import java.time.Duration;
import java.util.HashMap;
import java.util.Map;
import java.util.function.LongSupplier;

/**
 * Keeps a minimum interval between two requests to the same host, so that gameplay can never hammer an external
 * provider. A request that would have to wait longer than the allowed maximum is rejected instead of queued, so
 * players get a controlled answer quickly.
 */
public final class RequestThrottle {

    private final long intervalNanos;
    private final long maxWaitNanos;
    private final LongSupplier nanoClock;
    private final Sleeper sleeper;
    private final Map<String, Long> nextFreeSlot = new HashMap<>();

    /**
     * Creates a throttle.
     *
     * @param minInterval the minimum time between two requests to the same host
     * @param maxWait the longest time a request may wait for its slot
     * @param nanoClock the monotonic clock, in nanoseconds
     * @param sleeper how to wait
     */
    public RequestThrottle(
            final Duration minInterval, final Duration maxWait, final LongSupplier nanoClock, final Sleeper sleeper) {
        this.intervalNanos = minInterval.toNanos();
        this.maxWaitNanos = maxWait.toNanos();
        this.nanoClock = nanoClock;
        this.sleeper = sleeper;
    }

    /**
     * Blocks until the host may be called again.
     *
     * @param host the provider host
     * @throws ThrottledException when the slot is further away than the allowed waiting time
     * @throws InterruptedException when the waiting thread is interrupted
     */
    public void acquire(final String host) throws ThrottledException, InterruptedException {
        final long waitNanos;
        synchronized (this) {
            final long now = nanoClock.getAsLong();
            final long slot = Math.max(now, nextFreeSlot.getOrDefault(host, now));
            waitNanos = slot - now;
            if (waitNanos > maxWaitNanos) {
                throw new ThrottledException();
            }
            nextFreeSlot.put(host, slot + intervalNanos);
        }
        if (waitNanos > 0) {
            sleeper.sleep(Duration.ofNanos(waitNanos));
        }
    }
}
