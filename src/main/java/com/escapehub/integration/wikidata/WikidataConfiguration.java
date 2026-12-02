package com.escapehub.integration.wikidata;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Configuration;

/**
 * Enables the typed Wikidata endpoint configuration. The HTTP client builder, with its timeouts, retries and rate
 * limit, comes from {@code ExternalApiConfiguration} (US-034).
 */
@Configuration
@EnableConfigurationProperties(WikidataProperties.class)
public class WikidataConfiguration {
}
