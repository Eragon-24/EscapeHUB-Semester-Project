
package com.escapehub.integration.correlation;

import com.escapehub.integration.reliability.ExternalFailureLog;
import com.escapehub.puzzle.application.PuzzleFactUnavailableException;
import java.net.URI;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import tools.jackson.databind.JsonNode;

/** Server-side HTTP adapter that fetches and validates work records from Open Library. */
public class HttpOpenLibraryWorkLookup implements OpenLibraryWorkLookup {

    private static final Pattern YEAR_PATTERN = Pattern.compile("\\b(1[0-9]{3}|20[0-9]{2})\\b");
    private static final Pattern WORK_ID_PATTERN = Pattern.compile("OL[1-9][0-9]*W");

    private static final String SEARCH_URL =
            "https://openlibrary.org/search.json?q=key%3A%2Fworks%2F";

    private final RestClient client;
    private final CorrelatedArchiveProperties properties;

    /** Creates the Open Library adapter using the shared RestClient builder and properties. */
    public HttpOpenLibraryWorkLookup(
            final RestClient.Builder builder,
            final CorrelatedArchiveProperties properties) {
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

            if (response == null || response.isMissingNode() || response.isNull()) {
                throw new IllegalArgumentException("Open Library response is empty");
            }

            final String key = requiredText(response.path("key"));

            if (!key.equals("/works/" + workId)) {
                throw new IllegalArgumentException(
                        "Open Library work key does not match requested work id");
            }

            final String title = requiredText(response.path("title"));

            // Prefer the Search API's first_publish_year.
            // Some Work records contain an inconsistent first_publish_date.
            final Integer searchYear = fetchYearFromSearch(workId, title);

            if (searchYear != null) {
                return new OpenLibraryWork(workId, title, searchYear);
            }

            // Fall back to the Work endpoint's first_publish_date.
            final JsonNode publishDate = response.path("first_publish_date");

            if (publishDate.isTextual() && !publishDate.asText().isBlank()) {
                return new OpenLibraryWork(
                        workId,
                        title,
                        extractYear(publishDate.asText()));
            }

            throw new IllegalArgumentException(
                    "Open Library does not provide a valid publication year");

        } catch (final RestClientException | IllegalArgumentException exception) {
            throw ExternalFailureLog.unavailable("open-library", exception);
        }
    }

    private Integer fetchYearFromSearch(
            final String workId,
            final String expectedTitle) {

        final URI searchUri = URI.create(
                SEARCH_URL + workId
                        + "&fields=key,title,first_publish_year&limit=5");

        final JsonNode response = client.get()
                .uri(searchUri)
                .header("User-Agent", properties.userAgent())
                .retrieve()
                .body(JsonNode.class);

        final JsonNode docs = response == null ? null : response.path("docs");

        if (docs == null || !docs.isArray()) {
            return null;
        }

        for (final JsonNode doc : docs) {
            final String key = requiredText(doc.path("key"));

            if (("/works/" + workId).equals(key)) {
                final String title = requiredText(doc.path("title"));

                if (!titlesCorrelate(expectedTitle, title)) {
                    throw new IllegalArgumentException(
                            "Open Library search result title does not match Work record");
                }

                final JsonNode year = doc.path("first_publish_year");

                if (year.isNumber() && year.asInt() > 0) {
                    return year.asInt();
                }

                return null;
            }
        }

        return null;
    }

    private static boolean titlesCorrelate(
            final String first,
            final String second) {

        final String normalizedFirst = normalizeTitle(first);
        final String normalizedSecond = normalizeTitle(second);

        return !normalizedFirst.isEmpty()
                && !normalizedSecond.isEmpty()
                && (normalizedFirst.equals(normalizedSecond)
                || normalizedFirst.contains(normalizedSecond)
                || normalizedSecond.contains(normalizedFirst));
    }

    private static String normalizeTitle(final String title) {
        return title == null
                ? ""
                : title.toLowerCase(java.util.Locale.ROOT)
                .replaceAll("[^a-z0-9]+", " ")
                .trim();
    }

    private static int extractYear(final String publishDate) {
        final Matcher matcher = YEAR_PATTERN.matcher(publishDate);

        if (!matcher.find()) {
            throw new IllegalArgumentException(
                    "Open Library first_publish_date has no valid 4-digit year");
        }

        return Integer.parseInt(matcher.group(1));
    }

    private static String requiredText(final JsonNode value) {
        if (value == null || value.isMissingNode() || value.isNull()
                || !value.isTextual() || value.asText().isBlank()) {
            throw new IllegalArgumentException(
                    "Open Library response is missing a required field");
        }

        return value.asText().trim();
    }
}
