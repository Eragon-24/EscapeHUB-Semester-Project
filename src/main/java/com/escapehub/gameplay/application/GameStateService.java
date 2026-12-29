
package com.escapehub.gameplay.application;

import com.escapehub.gameplay.domain.Game;
import com.escapehub.gameplay.domain.GameSession;
import com.escapehub.gameplay.domain.GameState;
import com.escapehub.gameplay.domain.GameStatus;
import com.escapehub.gameplay.domain.ItemInteractionResult;
import com.escapehub.gameplay.domain.ItemInteractionRule;
import com.escapehub.gameplay.domain.ItemType;
import com.escapehub.gameplay.domain.MissionCompletion;
import com.escapehub.gameplay.domain.MissionRun;
import com.escapehub.gameplay.domain.MissionStage;
import com.escapehub.gameplay.domain.RouteDiscovery;
import com.escapehub.gameplay.domain.RouteMap;
import com.escapehub.gameplay.domain.SessionParticipants;
import com.escapehub.gameplay.domain.SharedStateUpdate;
import com.escapehub.gameplay.domain.StageProgression;
import com.escapehub.mission.application.MissionCatalog;
import com.escapehub.mission.domain.MissionDefinition;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

@Service
public class GameStateService {

    private static final String CURRENT_ROOM_KEY = "game.currentRoomId";
    private static final String EXIT_UNLOCKED_KEY = "game.exitUnlocked";
    private static final String STATUS_KEY = "game.status";
    private static final String STAGE_KEY_PREFIX = "progress.stages.";

    private final GameSessionRepository gameSessionRepository;
    private final SessionParticipantsRepository participantsRepository;
    private final GameRepository gameRepository;
    private final MissionRunRepository missionRuns;
    private final SessionUpdateChannel updateChannel;
    private final Clock clock;
    private final StageProgression defaultStageProgression;
    private final MissionCatalog missionCatalog;

    /**
     * Creates the service with configuration-based mission loading.
     *
     * @param gameSessionRepository session storage
     * @param participantsRepository participant storage
     * @param gameRepository game storage
     * @param missionRuns mission run storage
     * @param updateChannel shared update channel
     * @param clock source of the current time
     * @param missionCatalog configured mission definitions
     */
    @Autowired
    public GameStateService(
            final GameSessionRepository gameSessionRepository,
            final SessionParticipantsRepository participantsRepository,
            final GameRepository gameRepository,
            final MissionRunRepository missionRuns,
            final SessionUpdateChannel updateChannel,
            final Clock clock,
            final MissionCatalog missionCatalog) {
        this(
                gameSessionRepository,
                participantsRepository,
                gameRepository,
                missionRuns,
                updateChannel,
                clock,
                null,
                missionCatalog);
    }

    /**
     * Backward-compatible constructor using the laboratory mission progression.
     */
    public GameStateService(
            final GameSessionRepository gameSessionRepository,
            final SessionParticipantsRepository participantsRepository,
            final GameRepository gameRepository,
            final MissionRunRepository missionRuns,
            final SessionUpdateChannel updateChannel,
            final Clock clock) {
        this(
                gameSessionRepository,
                participantsRepository,
                gameRepository,
                missionRuns,
                updateChannel,
                clock,
                StageProgression.laboratory(),
                null);
    }

    /**
     * Creates the service with a specific stage progression (US-026).
     *
     * @param gameSessionRepository session storage
     * @param participantsRepository participant storage
     * @param gameRepository game storage
     * @param missionRuns mission run storage
     * @param updateChannel shared update channel
     * @param clock source of the current time
     * @param stageProgression fallback stage progression
     */
    public GameStateService(
            final GameSessionRepository gameSessionRepository,
            final SessionParticipantsRepository participantsRepository,
            final GameRepository gameRepository,
            final MissionRunRepository missionRuns,
            final SessionUpdateChannel updateChannel,
            final Clock clock,
            final StageProgression stageProgression) {
        this(
                gameSessionRepository,
                participantsRepository,
                gameRepository,
                missionRuns,
                updateChannel,
                clock,
                stageProgression,
                null);
    }

    private GameStateService(
            final GameSessionRepository gameSessionRepository,
            final SessionParticipantsRepository participantsRepository,
            final GameRepository gameRepository,
            final MissionRunRepository missionRuns,
            final SessionUpdateChannel updateChannel,
            final Clock clock,
            final StageProgression stageProgression,
            final MissionCatalog missionCatalog) {
        this.gameSessionRepository = gameSessionRepository;
        this.participantsRepository = participantsRepository;
        this.gameRepository = gameRepository;
        this.missionRuns = missionRuns;
        this.updateChannel = updateChannel;
        this.clock = clock;
        this.defaultStageProgression = stageProgression;
        this.missionCatalog = missionCatalog;
    }

    public synchronized GameState enterGame(final String joinCode, final String username) {
        final GameSession session = findSession(joinCode);
        requireParticipant(session, username);

        final MissionRun run = activeRun(session.id());
        final String initialRoomId = initialRoomIdFor(run);

        final Game game = gameRepository.findByMissionRunId(run.id())
                .orElseGet(() -> gameRepository.save(
                        new Game(session.id(), run.id(), initialRoomId)));

        return game.snapshot();
    }

    public synchronized Optional<GameState> getState(final String joinCode, final String username) {
        final GameSession session = findSession(joinCode);
        requireParticipant(session, username);
        return missionRuns.findActiveBySessionId(session.id())
                .flatMap(run -> gameRepository.findByMissionRunId(run.id()))
                .map(Game::snapshot);
    }

    public synchronized GameState changeRoom(
            final String joinCode, final String username, final String roomId) {
        final Game game = requireGame(joinCode, username);
        synchronized (game) {
            requireInProgress(game);

            if (roomId == null || roomId.isBlank()) {
                throw new IllegalArgumentException("Room id must not be blank");
            }

            final String requestedRoomId = roomId.trim();
            validateRoomForMission(game, requestedRoomId);

            game.changeRoom(requestedRoomId);
            gameRepository.save(game);

            final GameState snapshot = game.snapshot();
            publishUpdate(snapshot, username, CURRENT_ROOM_KEY, snapshot.currentRoomId());
            return snapshot;
        }
    }

    private void validateRoomForMission(final Game game, final String roomId) {
        if (missionCatalog == null) {
            return;
        }

        final MissionRun run = missionRuns.findById(game.snapshot().missionRunId())
                .orElseThrow(() -> new IllegalStateException(
                        "Mission run not found"));

        final MissionDefinition mission = missionCatalog.findById(run.missionId())
                .orElseThrow(() -> new IllegalStateException(
                        "Mission not found: " + run.missionId()));

        final boolean roomExists = mission.rooms().stream()
                .anyMatch(room -> room.id().equals(roomId));

        if (!roomExists) {
            throw new IllegalArgumentException(
                    "Room does not belong to the active mission: " + roomId);
        }
    }

    public synchronized GameState updateAttribute(
            final String joinCode, final String username, final String key, final String value) {
        return mutateAttribute(joinCode, username, key, value).state();
    }

    /**
     * Applies an attribute change and returns the exact event published to the session subscribers.
     *
     * @param joinCode session join code
     * @param username authenticated participant
     * @param key attribute name
     * @param value new attribute value
     * @return the published event
     */
    public synchronized SharedStateUpdate updateAttributeAndPublish(
            final String joinCode, final String username, final String key, final String value) {
        return mutateAttribute(joinCode, username, key, value).update();
    }

    /**
     * US-022/US-024/US-026: records a puzzle that the server has already validated as solved,
     * grants its reward items and activates the stages whose requirements are now met.
     * This is the only way a stage is activated.
     *
     * @param joinCode session join code
     * @param username participant whose validated answer solved the puzzle
     * @param puzzleId the solved puzzle
     * @param rewards items the team receives for solving it
     * @return the new game state, or empty if the puzzle was already completed
     */
    public synchronized Optional<GameState> completePuzzle(
            final String joinCode,
            final String username,
            final String puzzleId,
            final Set<ItemType> rewards) {
        final Game game = requireGame(joinCode, username);
        synchronized (game) {
            requireInProgress(game);
            if (!game.completePuzzle(puzzleId)) {
                return Optional.empty();
            }

            final List<PendingUpdate> updates = new ArrayList<>();
            updates.add(new PendingUpdate(game.snapshot(), "progress.puzzles." + puzzleId, "true"));

            for (final ItemType item : rewards) {
                if (game.collectItem(item)) {
                    updates.add(new PendingUpdate(
                            game.snapshot(), "progress.items." + item.name(), "true"));
                }
            }

            activateReadyStages(game, updates);
            gameRepository.save(game);
            updates.forEach(update ->
                    publishUpdate(update.state(), username, update.key(), update.value()));

            return Optional.of(game.snapshot());
        }
    }

    /**
     * US-029: atomically verifies that the team holds the required item, consumes the item,
     * applies the interaction effects to the shared game state, persists, and publishes updates.
     *
     * @param joinCode session join code
     * @param username authenticated participant performing the interaction
     * @param rule validated interaction rule
     * @param item item selected by the participant
     * @return outcome of the item interaction attempt
     */
    public synchronized ItemInteractionResult useItemInInteraction(
            final String joinCode,
            final String username,
            final ItemInteractionRule rule,
            final ItemType item) {
        final Game game = requireGame(joinCode, username);
        synchronized (game) {
            requireInProgress(game);
            final String interactionKey = "interactions." + rule.interactionId();

            if ("COMPLETED".equals(game.snapshot().attributes().get(interactionKey))) {
                return ItemInteractionResult.alreadyCompleted(rule.interactionId());
            }

            if (!game.hasItem(item)) {
                return ItemInteractionResult.missingItem(rule.interactionId(), item);
            }

            if (rule.requiredItem() != item) {
                return ItemInteractionResult.incompatibleItem(rule.interactionId(), item);
            }

            final List<PendingUpdate> updates = new ArrayList<>();
            game.putAttribute(interactionKey, "COMPLETED");
            updates.add(new PendingUpdate(game.snapshot(), interactionKey, "COMPLETED"));

            if (game.consumeItem(item)) {
                updates.add(new PendingUpdate(
                        game.snapshot(), "progress.items." + item.name(), "false"));
            }

            if (rule.unlockedPuzzleId() != null && !rule.unlockedPuzzleId().isBlank()) {
                final String unlockKey = "unlocked.puzzles." + rule.unlockedPuzzleId();
                game.putAttribute(unlockKey, "true");
                updates.add(new PendingUpdate(game.snapshot(), unlockKey, "true"));
            }

            if (rule.unlocksExit() && game.unlockExit()) {
                updates.add(new PendingUpdate(game.snapshot(), EXIT_UNLOCKED_KEY, "true"));
            }

            gameRepository.save(game);
            updates.forEach(update ->
                    publishUpdate(update.state(), username, update.key(), update.value()));

            return ItemInteractionResult.accepted(
                    rule.interactionId(),
                    "Το αντικείμενο " + item.name() + " χρησιμοποιήθηκε και καταναλώθηκε.");
        }
    }

    /**
     * US-036: records a discovery of a branch route in the active mission run, if the run's progress allows it, and
     * completes the final objective when its last required discovery is made. The check and the changes happen as one
     * step, so a discovery is recorded exactly once. A locked or repeated attempt changes and publishes nothing.
     *
     * @param joinCode session join code
     * @param username participant who explores
     * @param routeMap routes of the mission
     * @param discovery discovery to make, taken from the same route map
     * @return what happened
     */
    public synchronized DiscoveryResult discover(
            final String joinCode,
            final String username,
            final RouteMap routeMap,
            final RouteDiscovery discovery) {
        final Game game = requireGame(joinCode, username);
        synchronized (game) {
            requireInProgress(game);
            final GameState before = game.snapshot();
            final boolean objectiveDone = "true".equals(before.attributes().get(RouteMap.OBJECTIVE_KEY));
            final Set<String> discovered = routeMap.discoveredIn(before.attributes());
            if (discovered.contains(discovery.id())) {
                return new DiscoveryResult(discovery.id(), DiscoveryResult.Status.ALREADY_DISCOVERED,
                        discovery.finding(), objectiveDone);
            }
            if (!routeMap.isAvailable(discovery, discovered, before.completedPuzzleIds())) {
                return new DiscoveryResult(discovery.id(), DiscoveryResult.Status.LOCKED,
                        discovery.lockedHint(), objectiveDone);
            }

            final List<PendingUpdate> updates = new ArrayList<>();
            final String key = RouteMap.DISCOVERY_KEY_PREFIX + discovery.id();
            game.putAttribute(key, "true");
            updates.add(new PendingUpdate(game.snapshot(), key, "true"));
            activateReadyStages(game, updates);
            final boolean completesObjective = !objectiveDone && routeMap
                    .discoveredIn(game.snapshot().attributes())
                    .containsAll(routeMap.objectiveDiscoveryIds());
            if (completesObjective) {
                game.putAttribute(RouteMap.OBJECTIVE_KEY, "true");
                updates.add(new PendingUpdate(game.snapshot(), RouteMap.OBJECTIVE_KEY, "true"));
            }
            gameRepository.save(game);
            updates.forEach(update -> publishUpdate(update.state(), username, update.key(), update.value()));
            return new DiscoveryResult(discovery.id(), DiscoveryResult.Status.DISCOVERED,
                    discovery.finding(), objectiveDone || completesObjective);
        }
    }

    /**
     * US-038: records the completion of the mission of the active run when the rule is satisfied. The check and the
     * change happen as one step, so of several simultaneous calls exactly one records the completion; every other
     * call, and every call after it, changes and publishes nothing.
     *
     * @param joinCode session join code
     * @param username participant who completes the mission
     * @param rule conditions of the mission completion
     * @return what happened, with the progress of the run
     */
    public synchronized MissionCompletionResult completeMission(
            final String joinCode, final String username, final MissionCompletion rule) {
        final Game game = requireGame(joinCode, username);
        synchronized (game) {
                        final GameState before = game.snapshot();
            if (before.status() == GameStatus.COMPLETED) {
                return new MissionCompletionResult(
                        MissionCompletionResult.Status.ALREADY_COMPLETED, before, List.of());
            }
            final List<MissionCompletion.Requirement> unmet = rule.unmet(before);
            if (!unmet.isEmpty()) {
                return new MissionCompletionResult(
                        MissionCompletionResult.Status.REQUIREMENTS_NOT_MET, before, unmet);
            }
            game.completeMission(Instant.now(clock));
            gameRepository.save(game);
            final GameState after = game.snapshot();
            publishUpdate(after, username, STATUS_KEY, GameStatus.COMPLETED.name());
            return new MissionCompletionResult(MissionCompletionResult.Status.COMPLETED, after, List.of());
        }
    }

    /** Records sequence actors and can require a different player for each action. */
    public synchronized PuzzleActionProgress performPuzzleAction(
            final String joinCode,
            final String username,
            final String puzzleId,
            final List<String> requiredActions,
            final int requiredDistinctPlayers,
            final String actionId,
            final Set<ItemType> rewards) {
        if (requiredActions == null || requiredActions.isEmpty()) {
            throw new IllegalArgumentException(
                    "An action sequence must contain at least one action");
        }

        if (requiredDistinctPlayers < 1) {
            throw new IllegalArgumentException(
                    "Required distinct players must be at least one");
        }

        final String progressKey = "progress.puzzleActions." + puzzleId;
        final String contributorsKey = progressKey + ".contributors";
        final String actionPlayersKey = progressKey + ".actionPlayers.";
        final String normalizedUsername = username.trim().toLowerCase(Locale.ROOT);
        final Game game = requireGame(joinCode, username);

        synchronized (game) {
            requireInProgress(game);
            final int total = requiredActions.size();
            // If every action needs a distinct player, no player may cover two stations.
            final boolean requiresDifferentPlayerPerAction = requiredDistinctPlayers == total;
            final GameState currentState = game.snapshot();

            if (currentState.completedPuzzleIds().contains(puzzleId)) {
                return new PuzzleActionProgress(total, total, false, true, true, false);
            }

            final String storedProgress = currentState.attributes().getOrDefault(progressKey, "0");
            final int completedActions;

            try {
                completedActions = Integer.parseInt(storedProgress);
            } catch (NumberFormatException e) {
                throw new IllegalStateException("Puzzle action progress is invalid", e);
            }

            if (completedActions < 0 || completedActions > total) {
                throw new IllegalStateException(
                        "Puzzle action progress is outside the configured sequence");
            }

            final boolean sequenceAlreadyComplete = completedActions == total;
            if (sequenceAlreadyComplete && requiresDifferentPlayerPerAction) {
                return new PuzzleActionProgress(total, total, false, false, false, false);
            }

            final String expectedAction = requiredActions.get(
                    sequenceAlreadyComplete ? total - 1 : completedActions);

            if (!expectedAction.equals(actionId)) {
                return new PuzzleActionProgress(
                        completedActions, total, false, false, false, false);
            }

            if (requiresDifferentPlayerPerAction) {
                for (int index = 0; index < completedActions; index++) {
                    final String previousPlayer = currentState.attributes()
                            .get(actionPlayersKey + index);
                    if (previousPlayer == null || previousPlayer.isBlank()
                            || previousPlayer.trim().equalsIgnoreCase(normalizedUsername)) {
                        return new PuzzleActionProgress(
                                completedActions, total, false, false, false, false);
                    }
                }
            }

            final Set<String> contributors = new LinkedHashSet<>();
            final String storedContributors =
                    currentState.attributes().getOrDefault(contributorsKey, "");

            if (!storedContributors.isBlank()) {
                for (final String contributor : storedContributors.split(",")) {
                    if (!contributor.isBlank()) {
                        contributors.add(contributor.trim().toLowerCase(Locale.ROOT));
                    }
                }
            }

            final boolean newContributor = contributors.add(normalizedUsername);
            final int nextAction = sequenceAlreadyComplete ? total : completedActions + 1;
            final List<PendingUpdate> actionUpdates = new ArrayList<>();

            if (!sequenceAlreadyComplete) {
                game.putAttribute(progressKey, Integer.toString(nextAction));
                actionUpdates.add(new PendingUpdate(
                        game.snapshot(), progressKey, Integer.toString(nextAction)));
                game.putAttribute(actionPlayersKey + completedActions, normalizedUsername);
                actionUpdates.add(new PendingUpdate(
                        game.snapshot(), actionPlayersKey + completedActions, normalizedUsername));
            }

            if (newContributor) {
                game.putAttribute(contributorsKey, String.join(",", contributors));
                actionUpdates.add(new PendingUpdate(
                        game.snapshot(), contributorsKey, String.join(",", contributors)));
            }

            if (!sequenceAlreadyComplete || newContributor) {
                gameRepository.save(game);
                actionUpdates.forEach(update -> publishUpdate(
                        update.state(), username, update.key(), update.value()));
            }

            if (nextAction == total && contributors.size() >= requiredDistinctPlayers) {
                final boolean completed =
                        completePuzzle(joinCode, username, puzzleId, rewards).isPresent();
                return new PuzzleActionProgress(total, total, true, completed, false, false);
            }

            final boolean waitingForPlayers = nextAction == total;
            return new PuzzleActionProgress(
                    nextAction, total, true, false, false, waitingForPlayers);
        }
    }

    private MutationResult mutateAttribute(
            final String joinCode, final String username, final String key, final String value) {
        final Game game = requireGame(joinCode, username);
        synchronized (game) {
            requireInProgress(game);
            game.putAttribute(key, value);
            gameRepository.save(game);
            final GameState snapshot = game.snapshot();
            final SharedStateUpdate update =
                    publishUpdate(snapshot, username, key.trim(), value);
            return new MutationResult(snapshot, update);
        }
    }

    private SharedStateUpdate publishUpdate(
            final GameState snapshot, final String username, final String key, final String value) {
        final SharedStateUpdate update = new SharedStateUpdate(
                snapshot.sessionId(),
                snapshot.version(),
                key,
                value,
                username.trim(),
                Instant.now(clock));
        updateChannel.publish(update);
        return update;
    }

    private void activateReadyStages(final Game game, final List<PendingUpdate> updates) {
        final GameState progress = game.snapshot();
        final StageProgression progression = stageProgressionFor(game);

        for (final MissionStage stage : progression.readyToActivate(
                progress.completedPuzzleIds(),
                progress.collectedItems(),
                discoveredIdsFor(game),
                progress.activeStageIds())) {
            if (game.activateStage(stage.id())) {
                updates.add(new PendingUpdate(
                        game.snapshot(), STAGE_KEY_PREFIX + stage.id(), "true"));
            }

            if (stage.unlocksExit() && game.unlockExit()) {
                updates.add(new PendingUpdate(
                        game.snapshot(), EXIT_UNLOCKED_KEY, "true"));
            }
        }
    }

    /**
     * Returns the progression configured for the mission of this game's run.
     * Legacy constructors continue to use their supplied fallback progression.
     */
    private StageProgression stageProgressionFor(final Game game) {
        if (missionCatalog == null) {
            return defaultStageProgression;
        }

        final MissionDefinition mission = missionDefinitionFor(game);
        final List<MissionStage> stages = mission.stages().stream()
                .map(stage -> new MissionStage(
                        stage.id(),
                        Set.copyOf(stage.requiredPuzzleIds()),
                        stage.requiredItems().stream()
                                .map(ItemType::valueOf)
                                .collect(Collectors.toSet()),
                        Set.copyOf(stage.requiredDiscoveryIds()),
                        stage.unlocksExit()))
                .toList();

        return new StageProgression(stages);
    }

    private Set<String> discoveredIdsFor(final Game game) {
        final GameState progress = game.snapshot();
        if (missionCatalog != null) {
            return missionDefinitionFor(game).routeMap().discoveredIn(progress.attributes());
        }

        return progress.attributes().entrySet().stream()
                .filter(entry -> entry.getKey().startsWith(RouteMap.DISCOVERY_KEY_PREFIX))
                .filter(entry -> "true".equals(entry.getValue()))
                .map(entry -> entry.getKey().substring(RouteMap.DISCOVERY_KEY_PREFIX.length()))
                .collect(Collectors.toSet());
    }

    private MissionDefinition missionDefinitionFor(final Game game) {
        final MissionRun run = missionRuns.findById(game.snapshot().missionRunId())
                .orElseThrow(() -> new IllegalStateException(
                        "Το mission run του παιχνιδιού δεν βρέθηκε."));

        return missionCatalog.findById(run.missionId())
                .orElseThrow(() -> new IllegalStateException(
                        "Η αποστολή δεν βρέθηκε: " + run.missionId()));
    }

    /**
     * Returns the initial room configured for the mission of this run.
     */
    private String initialRoomIdFor(final MissionRun run) {
        if (missionCatalog == null) {
            return Game.INITIAL_ROOM_ID;
        }

        return missionCatalog.findById(run.missionId())
                .orElseThrow(() -> new IllegalStateException(
                        "Η αποστολή δεν βρέθηκε: " + run.missionId()))
                .initialRoomId();
    }
     /**
     * US-038: refuses a change once the mission is completed. Called inside the lock of the game, before anything
     * is changed, so a refused change leaves the state and the published updates untouched.
     */
    private static void requireInProgress(final Game game) {
        if (game.isMissionCompleted()) {
            throw new MissionCompletedException();
        }
    }

    private Game requireGame(final String joinCode, final String username) {
        final GameSession session = findSession(joinCode);
        requireParticipant(session, username);

        return missionRuns.findActiveBySessionId(session.id())
                .flatMap(run -> gameRepository.findByMissionRunId(run.id()))
                .orElseThrow(() -> new IllegalStateException(
                        "Το παιχνίδι δεν έχει ξεκινήσει για αυτή τη συνεδρία."));
    }

    /**
     * Returns the active mission run of a session, starting its first run when the session has none yet.
     * Gameplay progress belongs to the run; the session keeps participants and authorization.
     */
    private MissionRun activeRun(final UUID sessionId) {
        return missionRuns.findActiveBySessionId(sessionId)
                .orElseGet(() -> missionRuns.save(
                        MissionRun.first(UUID.randomUUID(), sessionId, clock.instant())));
    }

    private GameSession findSession(final String joinCode) {
        if (joinCode == null || joinCode.isBlank()) {
            throw new IllegalArgumentException(
                    "Ο κωδικός συνεδρίας δεν μπορεί να είναι κενός.");
        }

        return gameSessionRepository.findByJoinCode(
                        joinCode.trim().toUpperCase(Locale.ROOT))
                .orElseThrow(() -> new GameSessionNotFoundException(
                        "Μη έγκυρος κωδικός συνεδρίας."));
    }

    private void requireParticipant(final GameSession session, final String username) {
        if (username == null || username.isBlank()) {
            throw new IllegalArgumentException("Απαιτείται σύνδεση χρήστη.");
        }

        final String name = username.trim();
        final Optional<SessionParticipants> participants =
                participantsRepository.findBySessionId(session.id());

        final boolean isMember = participants
                .map(p -> p.getPlayers().stream()
                        .anyMatch(player -> player.equalsIgnoreCase(name)))
                .orElse(session.creatorUsername().equalsIgnoreCase(name));

        if (!isMember) {
            throw new SecurityException("Δεν συμμετέχεις σε αυτή τη συνεδρία.");
        }

        if (participants.map(p -> !p.isActive()).orElse(false)) {
            throw new IllegalStateException("Η συνεδρία δεν είναι πλέον ενεργή.");
        }
    }

    private record MutationResult(GameState state, SharedStateUpdate update) {
    }

    private record PendingUpdate(GameState state, String key, String value) {
    }
}
