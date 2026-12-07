
package com.escapehub.mission.application;

import com.escapehub.mission.domain.MissionDefinition;
import java.util.List;
import java.util.Optional;

/**
 * Provides access to the available mission definitions.
 */
public interface MissionCatalog {

    /**
     * Returns all available missions.
     *
     * @return all mission definitions
     */
    List<MissionDefinition> findAll();

    /**
     * Finds a mission by its identifier.
     *
     * @param id mission identifier
     * @return the mission, if available
     */
    Optional<MissionDefinition> findById(String id);
}
