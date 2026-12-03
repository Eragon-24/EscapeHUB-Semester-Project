package com.escapehub.integration.correlation;

import com.escapehub.integration.wikidata.WikidataProperties;
import com.escapehub.integration.reliability.ExternalFailureLog;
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
            throw ExternalFailureLog.unavailable("wikidata", exception);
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
        final int year = extractEarliestPublicationYear(entity, puzzle.publicationDatePropertyId());
        final String openLibraryId = extractOpenLibraryWorkId(entity, puzzle.openLibraryIdPropertyId());
        return new WikidataWork(label, year, openLibraryId);
    }

    private static int extractEarliestPublicationYear(final JsonNode entity, final String propertyId) {
        if (entity == null) {
            throw new IllegalArgumentException("Wikidata entity is missing");
        }
        final JsonNode claims = entity.path("claims").path(propertyId);
        if (!claims.isArray() || claims.isEmpty()) {
            throw new IllegalArgumentException("Wikidata publication date claims are missing");
        }
        final Integer preferredYear = findEarliestYearForRank(claims, "preferred");
        if (preferredYear != null) {
            return preferredYear;
        }
        final Integer normalYear = findEarliestYearForRank(claims, "normal");
        if (normalYear != null) {
            return normalYear;
        }
        throw new IllegalArgumentException("Wikidata response has no valid publication year");
    }

    private static Integer findEarliestYearForRank(final JsonNode claims, final String targetRank) {
        Integer earliestYear = null;
        for (final JsonNode claim : claims) {
            if (!targetRank.equals(claimRank(claim))) {
                continue;
            }
            final JsonNode timeNode = claim.path("mainsnak").path("datavalue").path("value").path("time");
            if (timeNode.isTextual() && !timeNode.asText().isBlank()) {
                final int year = extractYear(timeNode.asText().trim());
                if (earliestYear == null || year < earliestYear) {
                    earliestYear = year;
                }
            }
        }
        return earliestYear;
    }

    private static String extractOpenLibraryWorkId(final JsonNode entity, final String propertyId) {
        if (entity == null) {
            throw new IllegalArgumentException("Wikidata entity is missing");
        }
        final JsonNode claims = entity.path("claims").path(propertyId);
        if (!claims.isArray() || claims.isEmpty()) {
            throw new IllegalArgumentException("Wikidata Open Library id claims are missing");
        }
        final String preferredId = findWorkIdForRank(claims, "preferred");
        if (preferredId != null) {
            return preferredId;
        }
        final String normalId = findWorkIdForRank(claims, "normal");
        if (normalId != null) {
            return normalId;
        }
        throw new IllegalArgumentException("Wikidata Open Library work id is invalid");
    }

    private static String findWorkIdForRank(final JsonNode claims, final String targetRank) {
        for (final JsonNode claim : claims) {
            if (!targetRank.equals(claimRank(claim))) {
                continue;
            }
            final JsonNode valueNode = claim.path("mainsnak").path("datavalue").path("value");
            if (valueNode.isTextual() && WORK_ID_PATTERN.matcher(valueNode.asText().trim()).matches()) {
                return valueNode.asText().trim();
            }
        }
        return null;
    }

    private static String claimRank(final JsonNode claim) {
        final String rawRank = claim.path("rank").asText();
        return rawRank == null || rawRank.isBlank() ? "normal" : rawRank;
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