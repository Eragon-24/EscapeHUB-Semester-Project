package com.escapehub.gameplay.application;

import com.escapehub.gameplay.domain.GameState;
import com.escapehub.gameplay.domain.MissionCompletion;
import java.util.List;

/**
 * US-038: what happened when a mission completion was attempted.
 *
 * @param status the outcome
 * @param state the progress of the run after the attempt
 * @param unmet the conditions that were not met; empty unless the status is {@link Status#REQUIREMENTS_NOT_MET}
 */
public record MissionCompletionResult(
        Status status, GameState state, List<MissionCompletion.Requirement> unmet) {

    /** Outcome of a completion attempt. */
    public enum Status {
        /** This call recorded the completion. */
        COMPLETED,
        /** The mission had already been completed; nothing changed. */
        ALREADY_COMPLETED,
        /** A required condition is missing; nothing changed. */
        REQUIREMENTS_NOT_MET
    }
}
