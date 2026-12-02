package com.escapehub.puzzle.infrastructure;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Configuration;

/** Enables data-driven puzzle definitions. */
@Configuration
@EnableConfigurationProperties(PuzzleCatalogProperties.class)
public class PuzzleCatalogConfiguration {
}
