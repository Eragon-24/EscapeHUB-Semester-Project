package com.escapehub.integration.correlation;

import java.util.Map;
import org.springframework.boot.context.properties.ConfigurationProperties;

/** Configuration for correlated Wikidata + Open Library puzzles. */
@ConfigurationProperties(prefix = "escapehub.integrations.correlated-archive")
public record CorrelatedArchiveProperties(
        String openLibraryWorkUrlTemplate,
        String userAgent,
        Map<String, ArchivePuzzle> puzzles) {

    /** Validates shared Open Library configuration and freezes puzzle entries. */
    public CorrelatedArchiveProperties {
        requireText(openLibraryWorkUrlTemplate, "Open Library work URL template");
        requireText(userAgent, "Correlated archive user agent");
        if (!openLibraryWorkUrlTemplate.contains("{workId}")) {
            throw new IllegalArgumentException("Open Library URL template must contain {workId}");
        }
        puzzles = puzzles == null ? Map.of() : Map.copyOf(puzzles);
    }

    private static void requireText(final String value, final String name) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(name + " must not be blank");
        }
    }

    /** Configuration for one correlated mission puzzle keyed by its puzzle id. */
    public record ArchivePuzzle(
            String wikidataItemId,
            String language,
            String publicationDatePropertyId,
            String openLibraryIdPropertyId,
            String promptTemplate) {

        /** Validates the configured property selectors and prompt template. */
        public ArchivePuzzle {
            requireText(wikidataItemId, "Wikidata item id");
            requireText(language, "Wikidata label language");
            requireText(publicationDatePropertyId, "Wikidata publication date property id");
            requireText(openLibraryIdPropertyId, "Wikidata Open Library property id");
            requireText(promptTemplate, "Correlated archive prompt template");
        }
    }
}