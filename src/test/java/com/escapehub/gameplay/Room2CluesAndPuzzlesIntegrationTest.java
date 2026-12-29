package com.escapehub.gameplay;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.escapehub.gameplay.application.CreateGameSessionService;
import com.escapehub.gameplay.application.GameStateService;
import com.escapehub.gameplay.application.JoinGameSessionService;
import com.escapehub.gameplay.domain.GameSession;
import com.escapehub.mission.application.MissionCatalog;
import com.escapehub.mission.domain.MissionDefinition;
import com.escapehub.puzzle.application.PuzzleCatalog;
import com.escapehub.puzzle.domain.AnswerValidator;
import com.escapehub.puzzle.domain.PuzzleDefinition;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

/**
 * Verifies Room 2 cross-room clues (shared journal handoff for Room 1 and Room 3)
 * and Room 2 puzzle configuration/validation without disturbing Room 1 definitions.
 */
@SpringBootTest
class Room2CluesAndPuzzlesIntegrationTest {

    @Autowired
    private WebApplicationContext context;

    @Autowired
    private CreateGameSessionService createSessionService;

    @Autowired
    private GameStateService gameStateService;

    @Autowired
    private JoinGameSessionService joinSessionService;

    @Autowired
    private MissionCatalog missionCatalog;

    @Autowired
    private PuzzleCatalog puzzleCatalog;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context)
                .apply(springSecurity())
                .build();
    }

    @Test
    void room2CluesAreSharedAcrossTeamJournalAndProtectAgainstDuplicatesAndOutsiders() throws Exception {
        final GameSession session = createSessionService.createSession("room2_alice");
        joinSessionService.joinSession(session.joinCode(), "room2_bob");

        final List<String> room2ClueIds = List.of(
                "ROOM2_ELEMENT_SEQUENCE_CLUE",
                "ROOM2_HISTORICAL_IMAGES_CLUE",
                "ROOM2_SWITCH_SEQUENCE_CLUE",
                "ROOM2_CAESAR_SECRET_CLUE",
                "ROOM2_ROOM3_ARCHIVE_LINK");

        for (final String clueId : room2ClueIds) {
            mockMvc.perform(post("/game-sessions/{joinCode}/journal", session.joinCode())
                            .with(user("room2_alice"))
                            .with(csrf())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"evidenceId\":\"" + clueId + "\"}"))
                    .andExpect(status().isCreated())
                    .andExpect(jsonPath("$.evidenceId").value(clueId));
        }

        // Duplicate entry in the same run is rejected with 409 Conflict
        mockMvc.perform(post("/game-sessions/{joinCode}/journal", session.joinCode())
                        .with(user("room2_bob"))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"evidenceId\":\"ROOM2_CAESAR_SECRET_CLUE\"}"))
                .andExpect(status().isConflict());

        // Outsider cannot add or view Room 2 clues
        mockMvc.perform(get("/game-sessions/{joinCode}/journal", session.joinCode())
                        .with(user("room2_outsider")))
                .andExpect(status().isForbidden());

        // Teammate in Room 1 sees all 5 clues and can search by handoff keywords
        mockMvc.perform(get("/game-sessions/{joinCode}/journal", session.joinCode())
                        .with(user("room2_bob")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(5));

        mockMvc.perform(get("/game-sessions/{joinCode}/journal", session.joinCode())
                        .param("q", "VHFUHW")
                        .with(user("room2_bob")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].evidenceId").value("ROOM2_CAESAR_SECRET_CLUE"));

        mockMvc.perform(get("/game-sessions/{joinCode}/journal", session.joinCode())
                        .param("q", "SPEC-204")
                        .with(user("room2_bob")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].evidenceId").value("ROOM2_ROOM3_ARCHIVE_LINK"));
    }

    @Test
    void room2PreviewLoadsInteractionUiAndCsrfAwareBindings() throws Exception {
        mockMvc.perform(get("/room2-preview.html").with(user("room2_alice")))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("id=\"room2-session-form\"")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("id=\"room2-nearby-status\"")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("id=\"room2-multiplayer-scope\"")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("/js/room2-interactions.js")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("/js/room2-preview.js")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("name=\"_csrf\"")));
    }

    @Test
    void enteringRoom2ActivatesItsPuzzlePromptsForTheSession() throws Exception {
        final GameSession session = createSessionService.createSession("room2_entering_player");
        gameStateService.enterGame(session.joinCode(), "room2_entering_player");

        mockMvc.perform(post("/game-sessions/{joinCode}/game/room", session.joinCode())
                        .with(user("room2_entering_player"))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"roomId\":\"room-2\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.currentRoomId").value("room-2"));

        mockMvc.perform(get("/game-sessions/{sessionId}/puzzles", session.id())
                        .with(user("room2_entering_player")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(3))
                .andExpect(jsonPath("$[?(@.id == 'room2-containment-code')]").exists());
    }

    @Test
    void room2PuzzlesAreConfiguredInLaboratoryMissionAndDoNotRegisterRoom1PuzzleIds() {
        final MissionDefinition laboratory = missionCatalog.findById("laboratory").orElseThrow();
        final MissionDefinition.Room room2 = laboratory.rooms().stream()
                .filter(room -> "room-2".equals(room.id()))
                .findFirst()
                .orElseThrow();

        assertEquals(
                List.of("room2-containment-code", "room2-specimen-cipher", "room2-microscope-sample"),
                room2.puzzleIds());

        // Room 1 clue handoff IDs must never be registered as Room 2 puzzle definitions
        for (final String room1Id : List.of(
                "element-sequence", "historical-images", "switch-sequence", "caesar-secret")) {
            assertFalse(room2.puzzleIds().contains(room1Id));
        }

        final AnswerValidator validator = new AnswerValidator();
        final Map<String, String> expectedSolutions = Map.of(
                "room2-containment-code", "427",
                "room2-specimen-cipher", "serum",
                "room2-microscope-sample", "spec-204");

        expectedSolutions.forEach((puzzleId, answer) -> {
            final PuzzleDefinition puzzle = puzzleCatalog.findById(puzzleId).orElseThrow();
            assertTrue(validator.validate(answer, puzzle.solution()));
            assertFalse(validator.validate("WRONG", puzzle.solution()));
        });
    }
}
