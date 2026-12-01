package com.escapehub.integration.wikidata;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import com.escapehub.puzzle.application.PuzzleFact;
import com.escapehub.puzzle.application.PuzzleFactUnavailableException;
import java.util.Optional;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

class WikidataElementFactProviderTest {

    private static final String ENDPOINT = "https://www.wikidata.org/wiki/Special:EntityData/Q677.json";
    private static final String USER_AGENT = "EscapeHub-test/0.7";

    @Test
    void mapsTheValidatedWikidataFieldsIntoTheGameplayFact() {
        final RestClient.Builder builder = RestClient.builder();
        final MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        server.expect(requestTo(ENDPOINT))
                .andExpect(header("User-Agent", USER_AGENT))
                .andRespond(withSuccess(validEntity(), MediaType.APPLICATION_JSON));
        final WikidataElementFactProvider provider = new WikidataElementFactProvider(builder, properties());

        final PuzzleFact fact = provider.findByPuzzleId("configured-puzzle").orElseThrow();

        assertEquals("26", fact.answer());
        assertTrue(fact.prompt().contains("Iron (Fe)"));
        server.verify();
    }

    @Test
    void ignoresPuzzleIdsThatAreNotConfiguredForWikidata() {
        final WikidataElementFactProvider provider = new WikidataElementFactProvider(
                RestClient.builder(), properties());

        assertEquals(Optional.empty(), provider.findByPuzzleId("chest"));
    }

    @Test
    void rejectsResponsesWithMissingRequiredFields() {
        final RestClient.Builder builder = RestClient.builder();
        final MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        server.expect(requestTo(ENDPOINT)).andRespond(withSuccess(
                "{\"entities\":{\"Q677\":{\"labels\":{\"en\":{\"value\":\"Iron\"}}}}}",
                MediaType.APPLICATION_JSON));
        final WikidataElementFactProvider provider = new WikidataElementFactProvider(builder, properties());

        assertThrows(PuzzleFactUnavailableException.class,
                () -> provider.findByPuzzleId("configured-puzzle"));
        server.verify();
    }

    @Test
    void rejectsMalformedAtomicNumbersEvenWhenTheHttpResponseIsSuccessful() {
        final RestClient.Builder builder = RestClient.builder();
        final MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        server.expect(requestTo(ENDPOINT)).andRespond(withSuccess(
                validEntity().replace("+26", "twenty-six"), MediaType.APPLICATION_JSON));
        final WikidataElementFactProvider provider = new WikidataElementFactProvider(builder, properties());

        assertThrows(PuzzleFactUnavailableException.class,
                () -> provider.findByPuzzleId("configured-puzzle"));
        server.verify();
    }

    private static WikidataProperties properties() {
        final WikidataProperties.FactPuzzle puzzle = new WikidataProperties.FactPuzzle(
                "Q677",
                "en",
                "P246",
                "P1086",
                "atomic number",
                WikidataProperties.AnswerType.POSITIVE_INTEGER,
                "The external record identifies {label} ({clue}). Enter its {answerLabel}.");
        return new WikidataProperties(
                ENDPOINT.replace("Q677", "{itemId}"), USER_AGENT, Map.of("configured-puzzle", puzzle));
    }

    private static String validEntity() {
        return """
                {
                  "entities": {
                    "Q677": {
                      "labels": {"en": {"value": "Iron"}},
                      "claims": {
                        "P246": [{"mainsnak": {"datavalue": {"value": "Fe"}}}],
                        "P1086": [{"mainsnak": {"datavalue": {"value": {"amount": "+26"}}}}]
                      }
                    }
                  }
                }
                """;
    }
}
