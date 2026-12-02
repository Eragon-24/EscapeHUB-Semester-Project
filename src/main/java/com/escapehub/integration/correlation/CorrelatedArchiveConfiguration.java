package com.escapehub.integration.correlation;

import com.escapehub.integration.reliability.ResilientPuzzleFactProvider;
import com.escapehub.integration.wikidata.WikidataElementFactProvider;
import com.escapehub.integration.wikidata.WikidataProperties;
import com.escapehub.puzzle.application.CompositePuzzleFactProvider;
import com.escapehub.puzzle.application.PuzzleFactProvider;
import java.util.List;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.client.RestClient;

/** Wires both Wikidata (US-032) and correlated Wikidata+Open Library (US-033) providers. */
@Configuration
@EnableConfigurationProperties(CorrelatedArchiveProperties.class)
public class CorrelatedArchiveConfiguration {

    /** Exposes one application-level PuzzleFactProvider delegating to all external adapters. */
    @Bean
    PuzzleFactProvider puzzleFactProvider(
            final RestClient.Builder builder,
            final WikidataProperties wikidataProperties,
            final CorrelatedArchiveProperties correlatedProperties) {
        final PuzzleFactProvider wikidataProvider =
                new WikidataElementFactProvider(builder, wikidataProperties);
        final WikidataWorkLookup wikidataWorkLookup =
                new HttpWikidataWorkLookup(builder, wikidataProperties);
        final OpenLibraryWorkLookup openLibraryWorkLookup =
                new HttpOpenLibraryWorkLookup(builder, correlatedProperties);
        final PuzzleFactProvider correlatedProvider = new CorrelatedArchiveFactProvider(
                wikidataWorkLookup, openLibraryWorkLookup, correlatedProperties);
        return new ResilientPuzzleFactProvider(
                new CompositePuzzleFactProvider(List.of(wikidataProvider, correlatedProvider)));
    }
}