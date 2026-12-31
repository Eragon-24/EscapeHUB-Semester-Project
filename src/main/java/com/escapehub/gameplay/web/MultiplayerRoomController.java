package com.escapehub.gameplay.web;

import com.escapehub.gameplay.application.GameSessionRepository;
import com.escapehub.gameplay.application.GameStateService;
import com.escapehub.gameplay.application.MissionRunRepository;
import com.escapehub.gameplay.application.RoomItemCatalog;
import com.escapehub.gameplay.application.SessionParticipantsRepository;
import com.escapehub.gameplay.domain.GameSession;
import com.escapehub.gameplay.domain.MissionRun;
import com.escapehub.gameplay.domain.Room;
import com.escapehub.gameplay.domain.SessionParticipants;
import com.escapehub.mission.application.MissionCatalog;
import com.escapehub.mission.domain.MissionDefinition;
import java.security.Principal;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseBody;

/**
 * Serves the multiplayer room layout and its read-only object-inspection resource.
 */
@Controller
public class MultiplayerRoomController {

    private static final String JOIN_CODE_PATTERN = "[A-Za-z0-9]{6}";

    private final GameSessionRepository gameSessionRepository;
    private final SessionParticipantsRepository participantsRepository;
    private final RoomItemCatalog itemCatalog;
    private final GameStateService gameStateService;
    private final MissionRunRepository missionRuns;
    private final MissionCatalog missionCatalog;

    private final Room room = new Room();

    /**
     * Creates the controller with configuration-based mission support.
     */
    @Autowired
    public MultiplayerRoomController(
            final GameSessionRepository gameSessionRepository,
            final SessionParticipantsRepository participantsRepository,
            final RoomItemCatalog itemCatalog,
            final GameStateService gameStateService,
            final MissionRunRepository missionRuns,
            final MissionCatalog missionCatalog) {
        this.gameSessionRepository = gameSessionRepository;
        this.participantsRepository = participantsRepository;
        this.itemCatalog = itemCatalog;
        this.gameStateService = gameStateService;
        this.missionRuns = missionRuns;
        this.missionCatalog = missionCatalog;
    }

    /**
     * Backward-compatible constructor for the legacy room tests.
     */
    public MultiplayerRoomController(
            final GameSessionRepository gameSessionRepository,
            final SessionParticipantsRepository participantsRepository,
            final RoomItemCatalog itemCatalog) {
        this.gameSessionRepository = gameSessionRepository;
        this.participantsRepository = participantsRepository;
        this.itemCatalog = itemCatalog;
        this.gameStateService = null;
        this.missionRuns = null;
        this.missionCatalog = null;
    }

    @GetMapping("/multiplayer-room")
    public String showRoom(
            @RequestParam(name = "session", required = false) final String session,
            @RequestParam(name = "sessionId", required = false) final String sessionId,
            final Principal principal,
            final Model model) {

        if (session != null && session.trim().matches(JOIN_CODE_PATTERN)
                && isAuthenticated(principal)) {
            final String normalizedCode = session.trim().toUpperCase(Locale.ROOT);
            model.addAttribute("activeSessionCode", normalizedCode);

            final boolean activeParticipant =
                    isActiveParticipant(normalizedCode, principal.getName());
            final boolean isCreator =
                    isSessionCreator(normalizedCode, principal.getName());

            model.addAttribute("canLeaveSession", activeParticipant);
            model.addAttribute("canEndSession", activeParticipant && isCreator);

            if (activeParticipant) {
                gameSessionRepository.findByJoinCode(normalizedCode)
                        .ifPresent(activeSession ->
                                model.addAttribute(
                                        "activeSessionId",
                                        activeSession.id().toString()
                                )
                        );
            }
        }

        if (sessionId != null && !sessionId.isBlank() && isAuthenticated(principal)) {
            model.addAttribute("activeSessionId", sessionId.trim());
        }

        populateRoomModel(session, sessionId, principal, model);

        model.addAttribute("canCreateSession", isAuthenticated(principal));

        if (!model.containsAttribute("canLeaveSession")) {
            model.addAttribute("canLeaveSession", false);
        }
        if (!model.containsAttribute("canEndSession")) {
            model.addAttribute("canEndSession", false);
        }

        return "multiplayer-room";
    }

    private void populateRoomModel(
            final String session,
            final String sessionId,
            final Principal principal,
            final Model model) {

        // Legacy defaults when no active game is available.
        model.addAttribute("roomName", room.getName());
        model.addAttribute("roomDescription", room.getDescription());
        model.addAttribute("interactiveItems",
                itemCatalog.roomItemsIn("abandoned-laboratory"));

        model.addAttribute(
                "inspectableObjects",
                room.getSelectableObjects().stream()
                        .filter(objectName -> room.inspect(objectName).isPresent())
                        .map(objectName -> new InspectableObject(objectName, objectName))
                        .toList()
        );

        if (gameStateService == null || missionRuns == null || missionCatalog == null
                || !isAuthenticated(principal)) {
            return;
        }

        final Optional<String> joinCode = resolveJoinCode(session, sessionId, principal);

        if (joinCode.isEmpty()) {
            return;
        }

        final Optional<com.escapehub.gameplay.domain.GameState> state =
                gameStateService.getState(joinCode.get(), principal.getName());

        if (state.isEmpty()) {
            return;
        }

        final Optional<MissionRun> run = missionRuns.findById(state.get().missionRunId());

        if (run.isEmpty()) {
            return;
        }

        final Optional<MissionDefinition> mission =
                missionCatalog.findById(run.get().missionId());

        if (mission.isEmpty()) {
            return;
        }

        final Optional<MissionDefinition.Room> currentRoom = mission.get().rooms().stream()
                .filter(candidate -> candidate.id().equals(state.get().currentRoomId()))
                .findFirst();

        if (currentRoom.isEmpty()) {
            return;
        }

        final MissionDefinition.Room roomDefinition = currentRoom.get();

        model.addAttribute("roomName", roomDefinition.name());
        model.addAttribute("roomDescription", roomDefinition.description());

        model.addAttribute(
                "interactiveItems",
                roomDefinition.items().entrySet().stream()
                        .sorted(java.util.Map.Entry.comparingByKey())
                        .map(entry -> new RoomItemCatalog.RoomItem(
                                entry.getKey(), entry.getValue()))
                        .toList()
        );
    }

    private Optional<String> resolveJoinCode(
            final String session,
            final String sessionId,
            final Principal principal) {

        if (session != null && session.trim().matches(JOIN_CODE_PATTERN)) {
            final String normalizedCode = session.trim().toUpperCase(Locale.ROOT);

            if (isActiveParticipant(normalizedCode, principal.getName())) {
                return Optional.of(normalizedCode);
            }
        }

        if (sessionId != null && !sessionId.isBlank()) {
            try {
                final UUID id = UUID.fromString(sessionId.trim());

                return gameSessionRepository.findById(id)
                        .map(GameSession::joinCode)
                        .filter(code -> isActiveParticipant(code, principal.getName()));
            } catch (IllegalArgumentException exception) {
                return Optional.empty();
            }
        }

        return Optional.empty();
    }

    private boolean isActiveParticipant(final String joinCode, final String username) {
        final Optional<GameSession> session = gameSessionRepository.findByJoinCode(joinCode);

        if (session.isEmpty()) {
            return false;
        }

        final GameSession gameSession = session.get();
        final Optional<SessionParticipants> participants = participantsRepository
                .findBySessionId(gameSession.id());

        if (participants.isEmpty()) {
            return gameSession.creatorUsername().equalsIgnoreCase(username);
        }

        final SessionParticipants sessionParticipants = participants.get();

        return sessionParticipants.isActive()
                && sessionParticipants.getPlayers().stream()
                .anyMatch(player -> player.equalsIgnoreCase(username));
    }

    private boolean isSessionCreator(final String joinCode, final String username) {
        return gameSessionRepository.findByJoinCode(joinCode)
                .map(session -> session.creatorUsername().equalsIgnoreCase(username))
                .orElse(false);
    }

    /**
     * Returns the existing inspection information for an object in the current room.
     *
     * @param objectName object selected in the room
     * @return the object's name and information, or not found when it is unavailable
     */
    @GetMapping("/api/room/objects/{objectName}/inspection")
    @ResponseBody
    public ResponseEntity<InspectionResult> inspectObject(
            @PathVariable final String objectName) {

        if (!room.getSelectableObjects().contains(objectName)) {
            return ResponseEntity.notFound().build();
        }

        final Optional<String> inspection = room.inspect(objectName);

        return inspection
                .map(description -> ResponseEntity.ok(
                        new InspectionResult(objectName, description)))
                .orElseGet(() -> ResponseEntity.notFound().build());
    }

    private boolean isAuthenticated(final Principal principal) {
        return principal != null && !"anonymousUser".equals(principal.getName());
    }

    /** Object identity and display name supplied to the room view. */
    public record InspectableObject(String id, String name) {
    }

    /** Informational response returned by the room inspection endpoint. */
    public record InspectionResult(String name, String description) {
    }
}