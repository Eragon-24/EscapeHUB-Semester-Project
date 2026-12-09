package com.escapehub.gameplay.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class StageProgressionTest {

    private final MissionStage vault =
            new MissionStage("vault", Set.of("chest"), Set.of(), false);
    private final MissionStage exit =
            new MissionStage("exit", Set.of("chest", "door"), Set.of(ItemType.LAB_KEY), true);
    private final StageProgression progression = new StageProgression(List.of(vault, exit));

    private List<String> ready(
            final Set<String> puzzles, final Set<ItemType> items, final Set<String> active) {
        return progression.readyToActivate(puzzles, items, active).stream().map(MissionStage::id).toList();
    }

    @Test
    void nothingActivatesWithoutProgress() {
        assertTrue(ready(Set.of(), Set.of(), Set.of()).isEmpty());
    }

    @Test
    void onlyTheStageWhoseRequirementsAreMetActivates() {
        assertEquals(List.of("vault"), ready(Set.of("chest"), Set.of(ItemType.LAB_KEY), Set.of()));
    }

    @Test
    void everyRequirementIsNeeded() {
        assertFalse(ready(Set.of("chest", "door"), Set.of(), Set.of()).contains("exit"));
        assertFalse(ready(Set.of("door"), Set.of(ItemType.LAB_KEY), Set.of()).contains("exit"));
        assertEquals(List.of("vault", "exit"),
                ready(Set.of("chest", "door"), Set.of(ItemType.LAB_KEY), Set.of()));
    }

    @Test
    void unrelatedProgressActivatesNothing() {
        assertTrue(ready(Set.of("other"), Set.of(ItemType.OFFICE_KEY), Set.of()).isEmpty());
    }

    @Test
    void activeStagesAreNotActivatedAgain() {
        assertTrue(ready(Set.of("chest"), Set.of(), Set.of("vault")).isEmpty());
    }

    @Test
    void laboratoryWaitsForBothRouteFindingsAndTheChestKeyBeforeActivatingTheExit() {
        final List<MissionStage> stages = StageProgression.laboratory()
                .readyToActivate(Set.of("chest", "control-panel"), Set.of(ItemType.LAB_KEY), Set.of(), Set.of());

        assertEquals(List.of("lab-power"), stages.stream().map(MissionStage::id).toList());
        assertEquals(List.of("lab-power"), StageProgression.laboratory().readyToActivate(
                Set.of("control-panel"), Set.of(ItemType.LAB_KEY), Set.of(), Set.of()).stream()
                .map(MissionStage::id).toList());

        final List<MissionStage> finalStage = StageProgression.laboratory()
                .readyToActivate(
                        Set.of("chest", "control-panel"),
                        Set.of(ItemType.LAB_KEY),
                        Set.of("archive-drawer"),
                        Set.of());
        assertTrue(finalStage.stream().noneMatch(MissionStage::unlocksExit));

        final List<MissionStage> readyWithFindingsFromBothRoutes = StageProgression.laboratory()
                .readyToActivate(
                        Set.of("chest", "control-panel"),
                        Set.of(ItemType.LAB_KEY),
                        Set.of("archive-drawer", "power-security-log"),
                        Set.of());
        assertEquals(List.of("exit", "lab-power"),
                readyWithFindingsFromBothRoutes.stream().map(MissionStage::id).toList());
        assertTrue(readyWithFindingsFromBothRoutes.get(0).unlocksExit());
    }

    @Test
    void laboratoryActivatesThePowerStageAfterTheControlPanel() {
        final List<MissionStage> stages = StageProgression.laboratory()
                .readyToActivate(Set.of("control-panel"), Set.of(), Set.of());

        assertEquals(List.of("lab-power"), stages.stream().map(MissionStage::id).toList());
        assertFalse(stages.get(0).unlocksExit());
    }

    @Test
    void invalidDefinitionsAreRejected() {
        assertThrows(IllegalArgumentException.class,
                () -> new MissionStage("free", Set.of(), Set.of(), false));
        assertThrows(IllegalArgumentException.class,
                () -> new MissionStage("Bad Id", Set.of("chest"), Set.of(), false));
        assertThrows(IllegalArgumentException.class, () -> new StageProgression(List.of(vault, vault)));
        assertThrows(IllegalArgumentException.class, () -> new StageProgression(null));
    }

    @Test
    void gameActivatesAStageOnlyOnceAndKeepsItInItsState() {
        final Game game = new Game(UUID.randomUUID(), UUID.randomUUID());

        assertTrue(game.activateStage("exit"));
        assertFalse(game.activateStage("exit"));

        assertEquals(Set.of("exit"), game.snapshot().activeStageIds());
        assertEquals(1, game.snapshot().version());
        assertEquals(game.snapshot(), Game.restore(game.snapshot()).snapshot());
        assertThrows(IllegalArgumentException.class, () -> game.activateStage(" "));
    }
}
