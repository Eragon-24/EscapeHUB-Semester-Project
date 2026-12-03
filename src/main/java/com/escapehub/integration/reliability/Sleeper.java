package com.escapehub.integration.reliability;

import java.time.Duration;

/** Waits for a duration; replaceable in tests so that retry and throttling tests do not really sleep. */
@FunctionalInterface
public interface Sleeper {

    /** The real sleeper. */
    Sleeper THREAD = Thread::sleep;

    /**
     * Waits for the given duration.
     *
     * @param duration how long to wait
     * @throws InterruptedException when the waiting thread is interrupted
     */
    void sleep(Duration duration) throws InterruptedException;
}
