package com.escapehub.integration.correlation;

/** Port for retrieving publication details for a work from Open Library. */
public interface OpenLibraryWorkLookup {

    /**
     * Fetches and validates the Open Library work identified by the first lookup.
     *
     * @param workId Open Library work identifier (for example {@code OL481122W})
     * @return validated internal Open Library record
     */
    OpenLibraryWork fetchByWorkId(String workId);

    /** Internal representation of the Open Library fields used for correlation. */
    record OpenLibraryWork(String workId, String title, int firstPublishYear) {
    }
}