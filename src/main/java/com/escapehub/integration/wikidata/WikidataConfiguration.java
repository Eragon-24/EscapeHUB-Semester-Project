package com.escapehub.integration.wikidata;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.client.RestClient;

/** Enables the typed Wikidata endpoint configuration. */
@Configuration
@EnableConfigurationProperties(WikidataProperties.class)
public class WikidataConfiguration {

    /** Supplies a client builder in the modular web stack without binding to a provider in gameplay code. */
    @Bean
    @ConditionalOnMissingBean(RestClient.Builder.class)
    RestClient.Builder restClientBuilder() {
        return RestClient.builder();
    }
}
