package com.escapehub.gameplay.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.escapehub.gameplay.domain.MissionCompletion.Requirement;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

/** US-038: the conditions under which a mission may be completed. */
class MissionCompletionTest {

    private static Game gameWith(final boolean exitUnlocked, final boolean objective) {
        final Game game = new Game(java.util.UUID.randomUUID(), java.util.UUID.randomUUID());
        if (exitUnlocked) {
            game.unlockExit();
        }
        if (objective) {
            game.putAttribute(RouteMap.OBJECTIVE_KEY, "true");
        }
        return game;
    }

    @Test
    void theLaboratoryMissionNeedsTheExitAndTheFinalObjective() {
        final MissionCompletion rule = MissionCompletion.laboratory();

        assertEquals(List.of(Requirement.EXIT_UNLOCKED, Requirement.FINAL_OBJECTIVE),
                rule.unmet(gameWith(false, false).snapshot()));
        assertEquals(List.of(Requirement.FINAL_OBJECTIVE), rule.unmet(gameWith(true, false).snapshot()));
        assertEquals(List.of(Requirement.EXIT_UNLOCKED), rule.unmet(gameWith(false, true).snapshot()));
        assertTrue(rule.unmet(gameWith(true, true).snapshot()).isEmpty());
    }

    @Test
    void anObjectiveThatIsNotTrueDoesNotCount() {
        final Game game = gameWith(true, false);
        game.putAttribute(RouteMap.OBJECTIVE_KEY, "false");

        assertEquals(List.of(Requirement.FINAL_OBJECTIVE), MissionCompletion.laboratory().unmet(game.snapshot()));
    }

    @Test
    void aRuleWithoutRequirementsIsRejected() {
        assertThrows(IllegalArgumentException.class, () -> new MissionCompletion(Set.of()));
        assertThrows(IllegalArgumentException.class, () -> new MissionCompletion(null));
    }

    @Test
    void everyRequirementHasAMessage() {
        for (final Requirement requirement : Requirement.values()) {
            assertTrue(!requirement.description().isBlank());
        }
    }
}
