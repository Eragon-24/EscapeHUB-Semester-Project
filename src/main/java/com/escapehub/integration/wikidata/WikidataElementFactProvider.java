package com.escapehub.integration.wikidata;

import com.escapehub.puzzle.application.PuzzleFact;
import com.escapehub.puzzle.application.PuzzleFactProvider;
import com.escapehub.puzzle.application.PuzzleFactUnavailableException;

import java.util.Optional;
import java.util.regex.Pattern;

import org.springframework.stereotype.Component;
import com.escapehub.integration.reliability.ExternalFailureLog;
import java.util.Optional;
import java.util.regex.Pattern;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import tools.jackson.databind.JsonNode;

/**
 * Server-side Wikidata adapter that maps configured entity properties into application puzzle facts.
 */
@Component
/** Server-side Wikidata adapter that maps configured entity properties into application puzzle facts. */
public class WikidataElementFactProvider implements PuzzleFactProvider {

    private static final Pattern POSITIVE_INTEGER = Pattern.compile("\\+?[1-9][0-9]*");

    private final RestClient client;
    private final WikidataProperties properties;

    /**
     * Creates the client with a Wikimedia-identifiable User-Agent.
     */
    public WikidataElementFactProvider(final RestClient.Builder builder, final WikidataProperties properties) {
        this.client = builder.build();
        this.properties = properties;
    }

    @Override
    public String sourceName() {
        return "Wikidata";
    }

    @Override
    public Optional<PuzzleFact> findByPuzzleId(final String puzzleId) {
        final WikidataProperties.FactPuzzle puzzle = properties.puzzles().get(puzzleId);
        if (puzzle == null) {
            return Optional.empty();
        }
        try {
            final JsonNode response = client.get()
                    .uri(properties.entityDataUrlTemplate(), puzzle.itemId())
                    .header("User-Agent", properties.userAgent())
                    .retrieve()
                    .body(JsonNode.class);
            return Optional.of(mapResponse(response, puzzle));
        } catch (final RestClientException | IllegalArgumentException exception) {
            throw ExternalFailureLog.unavailable("wikidata", exception);
        }
    }


    private PuzzleFact mapResponse(final JsonNode response, final WikidataProperties.FactPuzzle puzzle) {
        final JsonNode entity = response == null
                ? null
                : response.path("entities").path(puzzle.itemId());
        final String label = requiredText(entity == null
                ? null
                : entity.path("labels").path(puzzle.language()).path("value"));
        final String clue = claimText(entity, puzzle.cluePropertyId());
        final String rawAnswer = claimText(entity, puzzle.answerPropertyId());
        final String answer = validateAnswer(rawAnswer, puzzle.answerType());
        final String prompt = puzzle.promptTemplate()
                .replace("{label}", label)
                .replace("{clue}", clue)
                .replace("{answerLabel}", puzzle.answerLabel());
        return new PuzzleFact(prompt, answer);
    }

    private static String claimText(final JsonNode entity, final String propertyId) {
        if (entity == null) {
            return requiredText(null);
        }
        final JsonNode value = entity.path("claims").path(propertyId).path(0)
                .path("mainsnak").path("datavalue").path("value");
        final JsonNode selectedValue = value.isObject() ? value.path("amount") : value;
        return requiredText(selectedValue);
    }

    private static String validateAnswer(final String answer, final WikidataProperties.AnswerType answerType) {
        if (answerType == WikidataProperties.AnswerType.POSITIVE_INTEGER) {
            if (!POSITIVE_INTEGER.matcher(answer).matches()) {
                throw new IllegalArgumentException("Wikidata answer is not a positive integer");
            }
            return answer.startsWith("+") ? answer.substring(1) : answer;
        }
        return answer;
    }

    private static String requiredText(final JsonNode value) {
        if (value == null || value.isMissingNode() || value.isNull()
                || !(value.isTextual() || value.isNumber()) || value.asText().isBlank()) {
            throw new IllegalArgumentException("Wikidata response is missing a required field");
        }
        return value.asText().trim();
    }
}