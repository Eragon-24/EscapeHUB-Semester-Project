package com.escapehub.gameplay.domain;

import java.util.Collection;
import java.util.List;
import java.util.Set;

/**
 * US-026: decides which stage of a mission must be activated for a given progress. The requirements are checked
 * with the existing unlock mechanism ({@link ExitAccessService}). The class holds no session state, so the same
 * instance serves every session.
 */
public final class StageProgression {

    private final List<MissionStage> stages;
    private final ExitAccessService accessService = new ExitAccessService();

    /**
     * Creates the progression of a mission.
     *
     * @param stages the stages in the order in which they are evaluated; their ids must be unique
     */
    public StageProgression(final List<MissionStage> stages) {
        if (stages == null) {
            throw new IllegalArgumentException("Stages must not be null");
        }
        if (stages.stream().map(MissionStage::id).distinct().count() != stages.size()) {
            throw new IllegalArgumentException("Stage ids must be unique");
        }
        this.stages = List.copyOf(stages);
    }

    /**
     * The laboratory exit needs the chest and control-panel puzzles, the chest key, and findings from the archive
     * and power routes. Completing the control panel sequence also activates the laboratory power stage.
     *
     * @return the laboratory progression
     */
    public static StageProgression laboratory() {
        return new StageProgression(List.of(
                new MissionStage("exit", Set.of("chest", "control-panel"), Set.of(ItemType.LAB_KEY),
                        Set.of("archive-drawer", "power-security-log"), true),
                new MissionStage("lab-power", Set.of("control-panel"), Set.of(), false)));
    }

    /**
     * Returns the stages that are not active yet and whose requirements are all met.
     *
     * @param completedPuzzleIds the completed puzzles
     * @param collectedItems the collected items
     * @param activeStageIds the stages that are already active
     * @return the stages to activate now, possibly none
     */
    public List<MissionStage> readyToActivate(
            final Collection<String> completedPuzzleIds,
            final Collection<ItemType> collectedItems,
            final Collection<String> activeStageIds) {
        return readyToActivate(completedPuzzleIds, collectedItems, Set.of(), activeStageIds);
    }

    /**
     * Returns the stages whose puzzle, item and route-finding requirements are met.
     *
     * @param completedPuzzleIds the completed puzzles
     * @param collectedItems the collected items
     * @param discoveredIds route findings made in the mission run
     * @param activeStageIds the stages that are already active
     * @return the stages to activate now, possibly none
     */
    public List<MissionStage> readyToActivate(
            final Collection<String> completedPuzzleIds,
            final Collection<ItemType> collectedItems,
            final Collection<String> discoveredIds,
            final Collection<String> activeStageIds) {
        return stages.stream()
                .filter(stage -> !activeStageIds.contains(stage.id()))
                .filter(stage -> requirementsMet(stage, completedPuzzleIds, collectedItems, discoveredIds))
                .toList();
    }

    private boolean requirementsMet(
            final MissionStage stage,
            final Collection<String> completedPuzzleIds,
            final Collection<ItemType> collectedItems,
            final Collection<String> discoveredIds) {
        final RoomExit gate = new RoomExit(
                stage.id(), stage.id(), stage.requiredItems(), stage.requiredPuzzleIds());
        return accessService.checkAccess(gate, completedPuzzleIds, collectedItems).allowed()
                && discoveredIds.containsAll(stage.requiredDiscoveryIds());
    }
}
