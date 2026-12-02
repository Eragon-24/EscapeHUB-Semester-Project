package com.escapehub.integration.correlation;

/** Port for retrieving a work reference and Open Library link from Wikidata. */
public interface WikidataWorkLookup {

    /**
     * Fetches and validates the work record from Wikidata.
     *
     * @param puzzle configuration selecting the Wikidata entity and properties
     * @return validated internal work record
     */
    WikidataWork fetch(CorrelatedArchiveProperties.ArchivePuzzle puzzle);

    /** Internal representation of the Wikidata work fields used for correlation. */
    record WikidataWork(String label, int publicationYear, String openLibraryWorkId) {
    }
}