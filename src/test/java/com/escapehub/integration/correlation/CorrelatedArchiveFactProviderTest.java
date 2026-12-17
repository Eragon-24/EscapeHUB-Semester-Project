package com.escapehub.integration.correlation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import com.escapehub.integration.wikidata.WikidataProperties;
import com.escapehub.puzzle.application.PuzzleFact;
import com.escapehub.puzzle.application.PuzzleFactUnavailableException;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

class CorrelatedArchiveFactProviderTest {

    private static final String USER_AGENT = "EscapeHub-test/0.7";

    @Test
    void correlatesWikidataAndOpenLibrarySequentiallyUsingFirstLookupWorkId() {
        final AtomicReference<String> requestedOpenLibraryId = new AtomicReference<>();
        final WikidataWorkLookup wikidataStub = puzzle ->
                new WikidataWorkLookup.WikidataWork("On the Origin of Species", 1859, "OL481122W");
        final OpenLibraryWorkLookup openLibraryStub = workId -> {
            requestedOpenLibraryId.set(workId);
            return new OpenLibraryWorkLookup.OpenLibraryWork(
                    workId, "On the Origin of Species", 1859);
        };
        final CorrelatedArchiveFactProvider provider =
                new CorrelatedArchiveFactProvider(wikidataStub, openLibraryStub, properties());

        final PuzzleFact fact = provider.findByPuzzleId("archive-record").orElseThrow();

        assertEquals("OL481122W", requestedOpenLibraryId.get());
        assertEquals("1859", fact.answer());
        assertTrue(fact.prompt().contains("On the Origin of Species"));
        assertTrue(fact.prompt().contains("OL481122W"));
    }

    @Test
    void verifiesFullHttpSequentialCorrelationAcrossWikidataAndOpenLibraryAdapters() {
        final RestClient.Builder wikidataBuilder = RestClient.builder();
        final MockRestServiceServer wikidataServer =
                MockRestServiceServer.bindTo(wikidataBuilder).build();
        final RestClient.Builder openLibraryBuilder = RestClient.builder();
        final MockRestServiceServer openLibraryServer =
                MockRestServiceServer.bindTo(openLibraryBuilder).build();

        wikidataServer.expect(requestTo("https://www.wikidata.org/wiki/Special:EntityData/Q20124.json"))
                .andExpect(header("User-Agent", USER_AGENT))
                .andRespond(withSuccess("""
                        {
                          "entities": {
                            "Q20124": {
                              "labels": {"en": {"value": "On the Origin of Species"}},
                              "claims": {
                                "P577": [{"rank": "normal",
                                  "mainsnak": {"datavalue": {"value": {"time": "+1859-11-24T00:00:00Z"}}}}],
                                "P648": [{"rank": "normal",
                                  "mainsnak": {"datavalue": {"value": "OL481122W"}}}]
                              }
                            }
                          }
                        }
                        """, MediaType.APPLICATION_JSON));

        openLibraryServer.expect(requestTo("https://openlibrary.org/works/OL481122W.json"))
                .andExpect(header("User-Agent", USER_AGENT))
                .andRespond(withSuccess(
                        "{\"key\":\"/works/OL481122W\","
                                + "\"title\":\"On the Origin of Species\","
                                + "\"first_publish_date\":\"1999\"}",
                        MediaType.APPLICATION_JSON));

        openLibraryServer.expect(requestTo(
                        "https://openlibrary.org/search.json?q=key%3A%2Fworks%2FOL481122W"
                                + "&fields=key,title,first_publish_year&limit=5"))
                .andExpect(header("User-Agent", USER_AGENT))
                .andRespond(withSuccess(
                        "{\"docs\":[{\"key\":\"/works/OL481122W\","
                                + "\"title\":\"On the Origin of Species\","
                                + "\"first_publish_year\":1859}]}",
                        MediaType.APPLICATION_JSON));

        final WikidataProperties wikidataProperties = new WikidataProperties(
                "https://www.wikidata.org/wiki/Special:EntityData/{itemId}.json",
                USER_AGENT,
                Map.of());
        final CorrelatedArchiveFactProvider provider = new CorrelatedArchiveFactProvider(
                new HttpWikidataWorkLookup(wikidataBuilder, wikidataProperties),
                new HttpOpenLibraryWorkLookup(openLibraryBuilder, properties()),
                properties());

        final PuzzleFact fact = provider.findByPuzzleId("archive-record").orElseThrow();

        assertEquals("1859", fact.answer());
        assertTrue(fact.prompt().contains("On the Origin of Species"));
        assertTrue(fact.prompt().contains("OL481122W"));
        wikidataServer.verify();
        openLibraryServer.verify();
    }

    @Test
    void rejectsWhenOpenLibraryWorkIdDoesNotMatchWikidataWorkId() {
        final WikidataWorkLookup wikidataStub = puzzle ->
                new WikidataWorkLookup.WikidataWork("On the Origin of Species", 1859, "OL481122W");
        final OpenLibraryWorkLookup openLibraryStub = workId ->
                new OpenLibraryWorkLookup.OpenLibraryWork("OL999999W", "On the Origin of Species", 1859);
        final CorrelatedArchiveFactProvider provider =
                new CorrelatedArchiveFactProvider(wikidataStub, openLibraryStub, properties());

        assertThrows(PuzzleFactUnavailableException.class,
                () -> provider.findByPuzzleId("archive-record"));
    }

    @Test
    void rejectsWhenPublicationYearsBetweenSourcesDoNotMatch() {
        final WikidataWorkLookup wikidataStub = puzzle ->
                new WikidataWorkLookup.WikidataWork("On the Origin of Species", 1859, "OL481122W");
        final OpenLibraryWorkLookup openLibraryStub = workId ->
                new OpenLibraryWorkLookup.OpenLibraryWork(workId, "On the Origin of Species", 1860);
        final CorrelatedArchiveFactProvider provider =
                new CorrelatedArchiveFactProvider(wikidataStub, openLibraryStub, properties());

        assertThrows(PuzzleFactUnavailableException.class,
                () -> provider.findByPuzzleId("archive-record"));
    }

    @Test
    void rejectsWhenTitlesBetweenSourcesDoNotCorrelate() {
        final WikidataWorkLookup wikidataStub = puzzle ->
                new WikidataWorkLookup.WikidataWork("On the Origin of Species", 1859, "OL481122W");
        final OpenLibraryWorkLookup openLibraryStub = workId ->
                new OpenLibraryWorkLookup.OpenLibraryWork(workId, "Completely Different Book", 1859);
        final CorrelatedArchiveFactProvider provider =
                new CorrelatedArchiveFactProvider(wikidataStub, openLibraryStub, properties());

        assertThrows(PuzzleFactUnavailableException.class,
                () -> provider.findByPuzzleId("archive-record"));
    }

    @Test
    void ignoresPuzzleIdsThatAreNotConfiguredForCorrelation() {
        final CorrelatedArchiveFactProvider provider = new CorrelatedArchiveFactProvider(
                puzzle -> {
                    throw new AssertionError("Should not call Wikidata");
                },
                workId -> {
                    throw new AssertionError("Should not call Open Library");
                },
                properties());

        assertEquals(Optional.empty(), provider.findByPuzzleId("chest"));
    }

    private static CorrelatedArchiveProperties properties() {
        final CorrelatedArchiveProperties.ArchivePuzzle puzzle =
                new CorrelatedArchiveProperties.ArchivePuzzle(
                        "Q20124",
                        "en",
                        "P577",
                        "P648",
                        "Cross-referenced archive record: \"{wikidataTitle}\" (Open Library {openLibraryWorkId}).");
        return new CorrelatedArchiveProperties(
                "https://openlibrary.org/works/{workId}.json",
                USER_AGENT,
                Map.of("archive-record", puzzle));
    }
}