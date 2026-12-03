package com.escapehub.integration.correlation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServerError;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import com.escapehub.integration.wikidata.WikidataProperties;
import com.escapehub.puzzle.application.PuzzleFactUnavailableException;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

class HttpWikidataWorkLookupTest {

    private static final String ENDPOINT = "https://www.wikidata.org/wiki/Special:EntityData/Q20124.json";
    private static final String USER_AGENT = "EscapeHub-test/0.7";

    @Test
    void parsesValidWikidataWorkResponse() {
        final RestClient.Builder builder = RestClient.builder();
        final MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        server.expect(requestTo(ENDPOINT))
                .andExpect(header("User-Agent", USER_AGENT))
                .andRespond(withSuccess(validEntity(), MediaType.APPLICATION_JSON));
        final HttpWikidataWorkLookup lookup = new HttpWikidataWorkLookup(builder, wikidataProperties());

        final WikidataWorkLookup.WikidataWork work = lookup.fetch(archivePuzzle());

        assertEquals("On the Origin of Species", work.label());
        assertEquals(1859, work.publicationYear());
        assertEquals("OL481122W", work.openLibraryWorkId());
        server.verify();
    }

    @Test
    void selectsEarliestNormalPublicationYearWhenNoPreferredClaimsExist() {
        final RestClient.Builder builder = RestClient.builder();
        final MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        final String multiDateEntity = """
                {
                  "entities": {
                    "Q20124": {
                      "labels": {"en": {"value": "On the Origin of Species"}},
                      "claims": {
                        "P577": [
                          {"rank": "deprecated", "mainsnak": {"datavalue": {"value": {"time": "+1800-01-01T00:00:00Z"}}}},
                          {"rank": "normal", "mainsnak": {"datavalue": {"value": {"time": "+1872-02-19T00:00:00Z"}}}},
                          {"rank": "normal", "mainsnak": {"datavalue": {"value": {"time": "+1859-11-24T00:00:00Z"}}}}
                        ],
                        "P648": [
                          {"rank": "normal", "mainsnak": {"datavalue": {"value": "OL481122W"}}}
                        ]
                      }
                    }
                  }
                }
                """;
        server.expect(requestTo(ENDPOINT))
                .andRespond(withSuccess(multiDateEntity, MediaType.APPLICATION_JSON));
        final HttpWikidataWorkLookup lookup = new HttpWikidataWorkLookup(builder, wikidataProperties());

        final WikidataWorkLookup.WikidataWork work = lookup.fetch(archivePuzzle());

        assertEquals(1859, work.publicationYear());
        server.verify();
    }

    @Test
    void prefersPreferredPublicationYearOverEarlierNormalClaims() {
        final RestClient.Builder builder = RestClient.builder();
        final MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        final String rankedDateEntity = """
                {
                  "entities": {
                    "Q20124": {
                      "labels": {"en": {"value": "On the Origin of Species"}},
                      "claims": {
                        "P577": [
                          {"rank": "deprecated", "mainsnak": {"datavalue": {"value": {"time": "+1800-01-01T00:00:00Z"}}}},
                          {"rank": "normal", "mainsnak": {"datavalue": {"value": {"time": "+1850-01-01T00:00:00Z"}}}},
                          {"rank": "preferred", "mainsnak": {"datavalue": {"value": {"time": "+1865-01-01T00:00:00Z"}}}},
                          {"rank": "preferred", "mainsnak": {"datavalue": {"value": {"time": "+1859-11-24T00:00:00Z"}}}}
                        ],
                        "P648": [
                          {"rank": "normal", "mainsnak": {"datavalue": {"value": "OL481122W"}}}
                        ]
                      }
                    }
                  }
                }
                """;
        server.expect(requestTo(ENDPOINT))
                .andRespond(withSuccess(rankedDateEntity, MediaType.APPLICATION_JSON));
        final HttpWikidataWorkLookup lookup = new HttpWikidataWorkLookup(builder, wikidataProperties());

        final WikidataWorkLookup.WikidataWork work = lookup.fetch(archivePuzzle());

        assertEquals(1859, work.publicationYear());
        server.verify();
    }

    @Test
    void rejectsWikidataResponseWithMissingRequiredFields() {
        final RestClient.Builder builder = RestClient.builder();
        final MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        server.expect(requestTo(ENDPOINT)).andRespond(withSuccess(
                "{\"entities\":{\"Q20124\":{\"labels\":{\"en\":{\"value\":\"On the Origin of Species\"}}}}}",
                MediaType.APPLICATION_JSON));
        final HttpWikidataWorkLookup lookup = new HttpWikidataWorkLookup(builder, wikidataProperties());

        assertThrows(PuzzleFactUnavailableException.class, () -> lookup.fetch(archivePuzzle()));
        server.verify();
    }

    @Test
    void rejectsWikidataResponseWithMalformedPublicationDate() {
        final RestClient.Builder builder = RestClient.builder();
        final MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        server.expect(requestTo(ENDPOINT)).andRespond(withSuccess(
                validEntity().replace("+1859-11-24T00:00:00Z", "unknown-date"),
                MediaType.APPLICATION_JSON));
        final HttpWikidataWorkLookup lookup = new HttpWikidataWorkLookup(builder, wikidataProperties());

        assertThrows(PuzzleFactUnavailableException.class, () -> lookup.fetch(archivePuzzle()));
        server.verify();
    }

    @Test
    void rejectsWikidataResponseWithInvalidOpenLibraryWorkId() {
        final RestClient.Builder builder = RestClient.builder();
        final MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        server.expect(requestTo(ENDPOINT)).andRespond(withSuccess(
                validEntity().replace("OL481122W", "INVALID-ID"),
                MediaType.APPLICATION_JSON));
        final HttpWikidataWorkLookup lookup = new HttpWikidataWorkLookup(builder, wikidataProperties());

        assertThrows(PuzzleFactUnavailableException.class, () -> lookup.fetch(archivePuzzle()));
        server.verify();
    }

    @Test
    void failsSafelyWhenWikidataReturnsServerError() {
        final RestClient.Builder builder = RestClient.builder();
        final MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        server.expect(requestTo(ENDPOINT)).andRespond(withServerError());
        final HttpWikidataWorkLookup lookup = new HttpWikidataWorkLookup(builder, wikidataProperties());

        assertThrows(PuzzleFactUnavailableException.class, () -> lookup.fetch(archivePuzzle()));
        server.verify();
    }

    private static WikidataProperties wikidataProperties() {
        return new WikidataProperties(
                ENDPOINT.replace("Q20124", "{itemId}"),
                USER_AGENT,
                Map.of());
    }

    private static CorrelatedArchiveProperties.ArchivePuzzle archivePuzzle() {
        return new CorrelatedArchiveProperties.ArchivePuzzle(
                "Q20124",
                "en",
                "P577",
                "P648",
                "Cross-referenced archive record: \"{wikidataTitle}\" (Open Library {openLibraryWorkId}).");
    }

    private static String validEntity() {
        return """
                {
                  "entities": {
                    "Q20124": {
                      "labels": {"en": {"value": "On the Origin of Species"}},
                      "claims": {
                        "P577": [{"rank": "normal", "mainsnak": {"datavalue": {"value": {"time": "+1859-11-24T00:00:00Z"}}}}],
                        "P648": [{"rank": "normal", "mainsnak": {"datavalue": {"value": "OL481122W"}}}]
                      }
                    }
                  }
                }
                """;
    }
}