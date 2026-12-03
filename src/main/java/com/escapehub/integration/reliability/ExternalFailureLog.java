package com.escapehub.integration.reliability;

import com.escapehub.puzzle.application.PuzzleFactUnavailableException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.web.client.RestClientResponseException;

/**
 * Turns any failure of an external lookup into the one controlled application outcome and logs a diagnostic line
 * that names the source and the kind of failure, never a URL, header, payload or stack trace.
 */
public final class ExternalFailureLog {

    private static final Logger LOG = LoggerFactory.getLogger(ExternalFailureLog.class);

    private ExternalFailureLog() {
    }

    /**
     * Logs the failure and returns the controlled exception to throw.
     *
     * @param source the provider, for example {@code wikidata}
     * @param cause the failure of the lookup
     * @return the player-safe exception that carries no provider detail
     */
    public static PuzzleFactUnavailableException unavailable(final String source, final RuntimeException cause) {
        if (cause instanceof RestClientResponseException response) {
            LOG.warn("External lookup failed: source={} kind=unsuccessful-response status={}",
                    source, response.getStatusCode().value());
        } else if (cause instanceof IllegalArgumentException) {
            // These messages are written by this project's own validation and contain no provider payload.
            LOG.warn("External lookup failed: source={} kind=invalid-data reason={}", source, cause.getMessage());
        } else {
            LOG.warn("External lookup failed: source={} kind={}", source, cause.getClass().getSimpleName());
        }
        return new PuzzleFactUnavailableException(cause);
    }
}
