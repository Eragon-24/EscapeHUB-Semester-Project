package com.escapehub.integration.reliability;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.time.Duration;
import org.junit.jupiter.api.Test;

/** AC-01: every timeout and limit is explicit, finite and bounded. */
class ExternalApiPropertiesTest {

    private static ExternalApiProperties with(
            final Duration connect, final Duration read, final Duration deadline, final int attempts) {
        return new ExternalApiProperties(connect, read, deadline, attempts, Duration.ofMillis(300),
                Duration.ofSeconds(2), Duration.ofSeconds(1), Duration.ofSeconds(2));
    }

    @Test
    void validValuesAreAccepted() {
        final ExternalApiProperties policy =
                with(Duration.ofSeconds(2), Duration.ofSeconds(5), Duration.ofSeconds(10), 3);

        assertEquals(Duration.ofSeconds(2), policy.connectTimeout());
        assertEquals(3, policy.maxAttempts());
    }

    @Test
    void missingZeroOrNegativeTimeoutsAreRejected() {
        assertThrows(IllegalArgumentException.class,
                () -> with(null, Duration.ofSeconds(5), Duration.ofSeconds(10), 3));
        assertThrows(IllegalArgumentException.class,
                () -> with(Duration.ZERO, Duration.ofSeconds(5), Duration.ofSeconds(10), 3));
        assertThrows(IllegalArgumentException.class,
                () -> with(Duration.ofSeconds(2), Duration.ofSeconds(-1), Duration.ofSeconds(10), 3));
        assertThrows(IllegalArgumentException.class,
                () -> with(Duration.ofSeconds(2), Duration.ofSeconds(5), Duration.ZERO, 3));
    }

    @Test
    void retriesCannotBeUnbounded() {
        assertThrows(IllegalArgumentException.class,
                () -> with(Duration.ofSeconds(2), Duration.ofSeconds(5), Duration.ofSeconds(10), 0));
        assertThrows(IllegalArgumentException.class,
                () -> with(Duration.ofSeconds(2), Duration.ofSeconds(5), Duration.ofSeconds(10), 6));
    }
}
