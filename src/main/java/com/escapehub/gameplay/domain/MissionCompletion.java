package com.escapehub.gameplay.domain;

import java.util.EnumSet;
import java.util.List;
import java.util.Set;

/**
 * US-038: the conditions under which a mission may be recorded as completed.
 *
 * <p>The class holds no session state, so the same instance serves every mission run. The conditions use the
 * progress the server already tracks: the exit of the mission (US-026) and its final objective (US-036).</p>
 */
public final class MissionCompletion {

    /** One condition of a mission completion. */
    public enum Requirement {
        /** The exit of the mission is unlocked. */
        EXIT_UNLOCKED("Η έξοδος δεν έχει ξεκλειδωθεί."),
        /** The final objective of the branch routes is completed. */
        FINAL_OBJECTIVE("Ο τελικός στόχος δεν έχει ολοκληρωθεί.");

        private final String description;

        Requirement(final String description) {
            this.description = description;
        }

        /**
         * Returns the message shown while the condition is not met.
         *
         * @return the message
         */
        public String description() {
            return description;
        }
    }

    private final Set<Requirement> requirements;

    /**
     * Creates the rule.
     *
     * @param requirements the conditions that must all hold; at least one
     */
    public MissionCompletion(final Set<Requirement> requirements) {
        if (requirements == null || requirements.isEmpty()) {
            throw new IllegalArgumentException("A mission completion needs at least one requirement");
        }
        this.requirements = EnumSet.copyOf(requirements);
    }

    /**
     * The rule of the laboratory mission: the exit is unlocked and the final objective is completed.
     *
     * @return the laboratory rule
     */
    public static MissionCompletion laboratory() {
        return new MissionCompletion(EnumSet.allOf(Requirement.class));
    }

    /**
     * Returns the conditions that the progress of a run does not meet yet.
     *
     * @param state the progress of the run
     * @return the unmet conditions in a stable order; empty when the mission can be completed
     */
    public List<Requirement> unmet(final GameState state) {
        return requirements.stream().filter(requirement -> !isMet(requirement, state)).toList();
    }

    private static boolean isMet(final Requirement requirement, final GameState state) {
        return switch (requirement) {
            case EXIT_UNLOCKED -> state.exitUnlocked();
            case FINAL_OBJECTIVE -> "true".equals(state.attributes().get(RouteMap.OBJECTIVE_KEY));
        };
    }
}
