package com.escapehub.integration.wikidata;

import java.util.Map;
import org.springframework.boot.context.properties.ConfigurationProperties;

/** Wikidata endpoint and per-puzzle data selection, all bound from application configuration. */
@ConfigurationProperties(prefix = "escapehub.integrations.wikidata")
public record WikidataProperties(
        String entityDataUrlTemplate,
        String userAgent,
        Map<String, FactPuzzle> puzzles) {

    /** Validates shared configuration and freezes the configured puzzle mappings. */
    public WikidataProperties {
        requireText(entityDataUrlTemplate, "Wikidata entity data URL template");
        requireText(userAgent, "Wikidata user agent");
        if (!entityDataUrlTemplate.contains("{itemId}")) {
            throw new IllegalArgumentException("Wikidata URL template must contain {itemId}");
        }
        puzzles = puzzles == null ? Map.of() : Map.copyOf(puzzles);
    }

    private static void requireText(final String value, final String name) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(name + " must not be blank");
        }
    }

    /** Provider-specific fields to read for one dynamic puzzle, keyed by its configured puzzle id. */
    public record FactPuzzle(
            String itemId,
            String language,
            String cluePropertyId,
            String answerPropertyId,
            String answerLabel,
            AnswerType answerType,
            String promptTemplate) {

        /** Validates the configured entity and field selectors. */
        public FactPuzzle {
            requireText(itemId, "Wikidata item id");
            requireText(language, "Wikidata label language");
            requireText(cluePropertyId, "Wikidata clue property id");
            requireText(answerPropertyId, "Wikidata answer property id");
            requireText(answerLabel, "Wikidata answer label");
            requireText(promptTemplate, "Wikidata puzzle prompt template");
            if (answerType == null) {
                throw new IllegalArgumentException("Wikidata answer type must be configured");
            }
        }
    }

    /** Accepted output shape for the selected Wikidata answer property. */
    public enum AnswerType {
        TEXT,
        POSITIVE_INTEGER
    }
}
