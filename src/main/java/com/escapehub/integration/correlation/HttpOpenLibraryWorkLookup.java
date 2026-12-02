package com.escapehub.integration.correlation;

import com.escapehub.integration.reliability.ExternalFailureLog;
import com.escapehub.puzzle.application.PuzzleFactUnavailableException;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import tools.jackson.databind.JsonNode;

/** Server-side HTTP adapter that fetches and validates work records from Open Library. */
public class HttpOpenLibraryWorkLookup implements OpenLibraryWorkLookup {

    private static final Pattern YEAR_PATTERN = Pattern.compile("\\b(1[0-9]{3}|20[0-9]{2})\\b");
    private static final Pattern WORK_ID_PATTERN = Pattern.compile("OL[1-9][0-9]*W");

    private final RestClient client;
    private final CorrelatedArchiveProperties properties;

    /** Creates the Open Library adapter using the shared RestClient builder and properties. */
    public HttpOpenLibraryWorkLookup(
            final RestClient.Builder builder, final CorrelatedArchiveProperties properties) {
        this.client = builder.build();
        this.properties = properties;
    }

    @Override
    public OpenLibraryWork fetchByWorkId(final String workId) {
        if (workId == null || !WORK_ID_PATTERN.matcher(workId).matches()) {
            throw new PuzzleFactUnavailableException();
        }
        try {
            final JsonNode response = client.get()
                    .uri(properties.openLibraryWorkUrlTemplate(), workId)
                    .header("User-Agent", properties.userAgent())
                    .retrieve()
                    .body(JsonNode.class);
            return mapResponse(response, workId);
        } catch (final RestClientException | IllegalArgumentException exception) {
            throw ExternalFailureLog.unavailable("open-library", exception);
        }
    }

    private static OpenLibraryWork mapResponse(final JsonNode response, final String expectedWorkId) {
        if (response == null || response.isMissingNode() || response.isNull()) {
            throw new IllegalArgumentException("Open Library response is empty");
        }
        final String key = requiredText(response.path("key"));
        if (!key.equals("/works/" + expectedWorkId)) {
            throw new IllegalArgumentException("Open Library work key does not match requested work id");
        }
        final String title = requiredText(response.path("title"));
        final String publishDate = requiredText(response.path("first_publish_date"));
        final int year = extractYear(publishDate);
        return new OpenLibraryWork(expectedWorkId, title, year);
    }

    private static int extractYear(final String publishDate) {
        final Matcher matcher = YEAR_PATTERN.matcher(publishDate);
        if (!matcher.find()) {
            throw new IllegalArgumentException("Open Library first_publish_date has no valid 4-digit year");
        }
        return Integer.parseInt(matcher.group(1));
    }

    private static String requiredText(final JsonNode value) {
        if (value == null || value.isMissingNode() || value.isNull()
                || !value.isTextual() || value.asText().isBlank()) {
            throw new IllegalArgumentException("Open Library response is missing a required field");
        }
        return value.asText().trim();
    }
}