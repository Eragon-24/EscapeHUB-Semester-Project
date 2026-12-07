
package com.escapehub.mission.infrastructure;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Configuration;

/** Enables configuration-based mission definitions. */
@Configuration
@EnableConfigurationProperties(MissionCatalogProperties.class)
public class MissionCatalogConfiguration {
}
