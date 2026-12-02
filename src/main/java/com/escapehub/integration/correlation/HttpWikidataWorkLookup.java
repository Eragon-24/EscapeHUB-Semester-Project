package com.escapehub.integration.correlation;

import com.escapehub.integration.wikidata.WikidataProperties;
import com.escapehub.puzzle.application.PuzzleFactUnavailableException;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import tools.jackson.databind.JsonNode;

/** Server-side HTTP adapter that reads work metadata and Open Library ids from Wikidata. */
public class HttpWikidataWorkLookup implements WikidataWorkLookup {

    private static final Pattern YEAR_PATTERN = Pattern.compile("\\+?(\\d{4})");
    private static final Pattern WORK_ID_PATTERN = Pattern.compile("OL[1-9][0-9]*W");

    private final RestClient client;
    private final WikidataProperties properties;

    /** Creates the Wikidata work lookup using the shared RestClient builder and configuration. */
    public HttpWikidataWorkLookup(final RestClient.Builder builder, final WikidataProperties properties) {
        this.client = builder.build();
        this.properties = properties;
    }

    @Override
    public WikidataWork fetch(final CorrelatedArchiveProperties.ArchivePuzzle puzzle) {
        try {
            final JsonNode response = client.get()
                    .uri(properties.entityDataUrlTemplate(), puzzle.wikidataItemId())
                    .header("User-Agent", properties.userAgent())
                    .retrieve()
                    .body(JsonNode.class);
            return mapResponse(response, puzzle);
        } catch (final RestClientException | IllegalArgumentException exception) {
            throw new PuzzleFactUnavailableException();
        }
    }

    private static WikidataWork mapResponse(
            final JsonNode response, final CorrelatedArchiveProperties.ArchivePuzzle puzzle) {
        final JsonNode entity = response == null
                ? null
                : response.path("entities").path(puzzle.wikidataItemId());
        final String label = requiredText(entity == null
                ? null
                : entity.path("labels").path(puzzle.language()).path("value"));
        final String rawDate = claimValue(entity, puzzle.publicationDatePropertyId(), "time");
        final int year = extractYear(rawDate);
        final String openLibraryId = claimValue(entity, puzzle.openLibraryIdPropertyId(), null);
        if (!WORK_ID_PATTERN.matcher(openLibraryId).matches()) {
            throw new IllegalArgumentException("Wikidata Open Library work id is invalid");
        }
        return new WikidataWork(label, year, openLibraryId);
    }

    private static String claimValue(final JsonNode entity, final String propertyId, final String objectField) {
        if (entity == null) {
            return requiredText(null);
        }
        final JsonNode value = entity.path("claims").path(propertyId).path(0)
                .path("mainsnak").path("datavalue").path("value");
        final JsonNode selected = objectField != null && value.isObject() ? value.path(objectField) : value;
        return requiredText(selected);
    }

    private static int extractYear(final String rawDate) {
        final Matcher matcher = YEAR_PATTERN.matcher(rawDate);
        if (!matcher.find()) {
            throw new IllegalArgumentException("Wikidata publication date does not contain a valid year");
        }
        return Integer.parseInt(matcher.group(1));
    }

    private static String requiredText(final JsonNode value) {
        if (value == null || value.isMissingNode() || value.isNull()
                || !value.isTextual() || value.asText().isBlank()) {
            throw new IllegalArgumentException("Wikidata work response is missing a required field");
        }
        return value.asText().trim();
    }
}