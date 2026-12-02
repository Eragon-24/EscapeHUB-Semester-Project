package com.escapehub.integration.correlation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.escapehub.puzzle.application.PuzzleFact;
import com.escapehub.puzzle.application.PuzzleFactUnavailableException;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;

class CorrelatedArchiveFactProviderTest {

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
                "EscapeHub-test/0.7",
                Map.of("archive-record", puzzle));
    }
}