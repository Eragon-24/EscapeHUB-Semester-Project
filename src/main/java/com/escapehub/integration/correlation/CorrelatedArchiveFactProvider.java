package com.escapehub.integration.correlation;

import com.escapehub.puzzle.application.PuzzleFact;
import com.escapehub.puzzle.application.PuzzleFactProvider;
import com.escapehub.puzzle.application.PuzzleFactUnavailableException;
import java.util.Locale;
import java.util.Optional;

/**
 * US-033: performs a sequential lookup across Wikidata and Open Library and applies
 * an explicit, deterministic correlation rule before exposing a {@link PuzzleFact}.
 */
public class CorrelatedArchiveFactProvider implements PuzzleFactProvider {

    private final WikidataWorkLookup wikidataLookup;
    private final OpenLibraryWorkLookup openLibraryLookup;
    private final CorrelatedArchiveProperties properties;

    /** Creates the provider with independently stubbable lookups for both external sources. */
    public CorrelatedArchiveFactProvider(
            final WikidataWorkLookup wikidataLookup,
            final OpenLibraryWorkLookup openLibraryLookup,
            final CorrelatedArchiveProperties properties) {
        this.wikidataLookup = wikidataLookup;
        this.openLibraryLookup = openLibraryLookup;
        this.properties = properties;
    }

    @Override
    public Optional<PuzzleFact> findByPuzzleId(final String puzzleId) {
        final CorrelatedArchiveProperties.ArchivePuzzle puzzle = properties.puzzles().get(puzzleId);
        if (puzzle == null) {
            return Optional.empty();
        }
        final WikidataWorkLookup.WikidataWork wikidataWork = wikidataLookup.fetch(puzzle);
        final OpenLibraryWorkLookup.OpenLibraryWork openLibraryWork =
                openLibraryLookup.fetchByWorkId(wikidataWork.openLibraryWorkId());
        return Optional.of(correlate(wikidataWork, openLibraryWork, puzzle));
    }

    private static PuzzleFact correlate(
            final WikidataWorkLookup.WikidataWork wikidataWork,
            final OpenLibraryWorkLookup.OpenLibraryWork openLibraryWork,
            final CorrelatedArchiveProperties.ArchivePuzzle puzzle) {
        if (!wikidataWork.openLibraryWorkId().equals(openLibraryWork.workId())) {
            throw new PuzzleFactUnavailableException();
        }
        if (wikidataWork.publicationYear() != openLibraryWork.firstPublishYear()) {
            throw new PuzzleFactUnavailableException();
        }
        if (!titlesCorrelate(wikidataWork.label(), openLibraryWork.title())) {
            throw new PuzzleFactUnavailableException();
        }
        final String prompt = puzzle.promptTemplate()
                .replace("{wikidataTitle}", wikidataWork.label())
                .replace("{openLibraryWorkId}", openLibraryWork.workId())
                .replace("{openLibraryTitle}", openLibraryWork.title());
        return new PuzzleFact(prompt, Integer.toString(wikidataWork.publicationYear()));
    }

    private static boolean titlesCorrelate(final String wikidataTitle, final String openLibraryTitle) {
        final String normalizedWiki = normalizeTitle(wikidataTitle);
        final String normalizedOpenLib = normalizeTitle(openLibraryTitle);
        if (normalizedWiki.isEmpty() || normalizedOpenLib.isEmpty()) {
            return false;
        }
        return normalizedWiki.equals(normalizedOpenLib)
                || normalizedOpenLib.contains(normalizedWiki)
                || normalizedWiki.contains(normalizedOpenLib);
    }

    private static String normalizeTitle(final String title) {
        return title == null
                ? ""
                : title.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", " ").trim();
    }
}