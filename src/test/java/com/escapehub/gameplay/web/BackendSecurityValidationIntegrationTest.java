package com.escapehub.gameplay.web;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.escapehub.gameplay.application.CreateGameSessionService;
import com.escapehub.gameplay.application.JoinGameSessionService;
import com.escapehub.gameplay.application.SessionUpdateChannel;
import com.escapehub.gameplay.application.SharedStateService;
import com.escapehub.gameplay.domain.Game;
import com.escapehub.gameplay.domain.GameSession;
import com.escapehub.gameplay.domain.GameState;
import com.escapehub.gameplay.domain.SharedStateUpdate;
import com.escapehub.puzzle.application.PuzzleFactProvider;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

/**
 * US-041: Verifies that locked rooms, routes, puzzles, items and session boundaries
 * cannot be bypassed through direct backend HTTP requests.
 */
@SpringBootTest
class BackendSecurityValidationIntegrationTest {

    @Autowired
    private WebApplicationContext context;

    @Autowired
    private CreateGameSessionService createService;

    @Autowired
    private JoinGameSessionService joinService;

    @Autowired
    private SharedStateService sharedState;

    @Autowired
    private SessionUpdateChannel channel;

    @MockitoBean(name = "puzzleFactProvider")
    private PuzzleFactProvider facts;

    private MockMvc mockMvc;
    private GameSession session;

    @BeforeEach
    void setUp() throws Exception {
        mockMvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
        org.mockito.Mockito.when(facts.sourceName()).thenReturn("Security validation provider");
        session = createService.createSession("sec_alice");
        joinService.joinSession(session.joinCode(), "sec_bob");
        mockMvc.perform(post("/game-sessions/" + session.joinCode() + "/game")
                        .with(user("sec_alice")).with(csrf()))
                .andExpect(status().isOk());
    }

    @Test
    void directStateRequestsCannotBypassLockedRoomsExitsPuzzlesInventoryOrInteractions() throws Exception {
        final List<SharedStateUpdate> stream = new ArrayList<>();
        channel.subscribe(session.id(), stream::add);

        final List<String> forbiddenKeys = List.of(
                "game.currentRoomId",
                "game.exitUnlocked",
                "game.status",
                "progress.puzzles.chest",
                "progress.items.LAB_KEY",
                "progress.stages.exit",
                "progress.routes.archive-drawer",
                "progress.objective.final",
                "inventory.lab-notebook",
                "interactions.storage-cabinet",
                "unlocked.puzzles.vault");

        for (final String key : forbiddenKeys) {
            mockMvc.perform(post("/game-sessions/" + session.id() + "/state")
                            .with(user("sec_alice")).with(csrf())
                            .param("key", key)
                            .param("value", "true"))
                    .andExpect(status().isBadRequest());
        }

        assertTrue(stream.isEmpty());
        assertSessionUntouched();
    }

    @Test
    void lockedBranchDiscoveriesCannotBeBypassedBeforePrerequisitesAreMet() throws Exception {
        mockMvc.perform(post("/game-sessions/" + session.id() + "/routes/archive/discoveries/archive-drawer")
                        .with(user("sec_alice")).with(csrf()))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value("LOCKED"))
                .andExpect(jsonPath("$.objectiveCompleted").value(false));

        mockMvc.perform(post("/game-sessions/" + session.id() + "/routes/chemistry/discoveries/chemistry-formula")
                        .with(user("sec_bob")).with(csrf()))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value("LOCKED"));

        mockMvc.perform(post("/game-sessions/" + session.id() + "/routes/power/discoveries/power-fuse-box")
                        .with(user("sec_alice")).with(csrf()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("DISCOVERED"));

        mockMvc.perform(post("/game-sessions/" + session.id() + "/routes/power/discoveries/power-security-log")
                        .with(user("sec_bob")).with(csrf()))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value("LOCKED"));

        mockMvc.perform(post("/game-sessions/" + session.id() + "/puzzles/chest/answer")
                        .with(user("sec_alice")).with(csrf())
                        .param("answer", "483920"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ACCEPTED"));

        mockMvc.perform(post("/game-sessions/" + session.id() + "/routes/power/discoveries/power-security-log")
                        .with(user("sec_bob")).with(csrf()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("DISCOVERED"));
    }

    @Test
    void orderedPuzzleCannotBeBypassedOutOfOrderAndItemInteractionRequiresCollectedItem() throws Exception {
        mockMvc.perform(post("/game-sessions/" + session.id() + "/puzzles/control-panel/actions/inspect")
                        .with(user("sec_alice")).with(csrf()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("REJECTED"))
                .andExpect(jsonPath("$.completedActions").value(0));

        mockMvc.perform(post("/game-sessions/" + session.id() + "/interactions/storage-cabinet/use-item")
                        .with(user("sec_alice")).with(csrf())
                        .param("item", "STORAGE_KEY"))
                .andExpect(jsonPath("$.accepted").value(false));

        mockMvc.perform(get("/game-sessions/" + session.id() + "/interactions").with(user("sec_alice")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value("storage-cabinet"))
                .andExpect(jsonPath("$[0].completed").value(false));

        assertSessionUntouched();
    }

    @Test
    void anonymousRequestsAcrossGameplayEndpointsAreBlocked() throws Exception {
        mockMvc.perform(get("/game-sessions/" + session.joinCode() + "/game"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/login"));
        mockMvc.perform(get("/game-sessions/" + session.id() + "/puzzles"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/login"));
        mockMvc.perform(get("/game-sessions/" + session.id() + "/routes"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/login"));
        mockMvc.perform(get("/game-sessions/" + session.id() + "/inventory"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/login"));
        mockMvc.perform(get("/game-sessions/" + session.id() + "/mission-runs"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/login"));
        mockMvc.perform(get("/api/v1/game-sessions/" + session.id() + "/puzzle-progress"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/login"));
        mockMvc.perform(get("/game-sessions/" + session.id() + "/events"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/login"));
        mockMvc.perform(get("/game-sessions/" + session.joinCode() + "/journal"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/login"));
        mockMvc.perform(post("/game-sessions/" + session.id() + "/routes/archive/discoveries/archive-logbook")
                        .with(csrf()))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/login"));
    }

    @Test
    void nonParticipantsCannotReadOrMutateAnotherTeamsSession() throws Exception {
        mockMvc.perform(get("/game-sessions/" + session.joinCode() + "/game").with(user("sec_mallory")))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/game-sessions/" + session.id() + "/state")
                        .with(user("sec_mallory")).with(csrf())
                        .param("key", "note").param("value", "tampered"))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/game-sessions/" + session.id() + "/objects/lab-notebook/interactions")
                        .with(user("sec_mallory")).with(csrf())
                        .param("action", "pickup"))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/game-sessions/" + session.id() + "/inventory").with(user("sec_mallory")))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/game-sessions/" + session.id() + "/puzzles").with(user("sec_mallory")))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/game-sessions/" + session.id() + "/puzzles/chest/answer")
                        .with(user("sec_mallory")).with(csrf())
                        .param("answer", "483920"))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/game-sessions/" + session.id() + "/puzzles/control-panel/actions/switch-on")
                        .with(user("sec_mallory")).with(csrf()))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/game-sessions/" + session.id() + "/routes").with(user("sec_mallory")))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/game-sessions/" + session.id() + "/routes/archive/discoveries/archive-logbook")
                        .with(user("sec_mallory")).with(csrf()))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/game-sessions/" + session.id() + "/mission-runs").with(user("sec_mallory")))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/game-sessions/" + session.id() + "/interactions/storage-cabinet/use-item")
                        .with(user("sec_mallory")).with(csrf())
                        .param("item", "STORAGE_KEY"))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/game-sessions/" + session.id() + "/puzzle-progress")
                        .with(user("sec_mallory")))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/game-sessions/" + session.id() + "/events").with(user("sec_mallory")))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/game-sessions/" + session.joinCode() + "/journal").with(user("sec_mallory")))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/game-sessions/" + session.joinCode() + "/journal")
                        .with(user("sec_mallory")).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"evidenceId\":\"lab-notebook\"}"))
                .andExpect(status().isForbidden());

        assertSessionUntouched();
    }

    @Test
    void stateChangingRequestsWithoutCsrfTokenAreForbidden() throws Exception {
        mockMvc.perform(post("/game-sessions/" + session.joinCode() + "/game").with(user("sec_alice")))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/game-sessions/" + session.id() + "/state")
                        .with(user("sec_alice")).param("key", "note").param("value", "ok"))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/game-sessions/" + session.id() + "/objects/lab-notebook/interactions")
                        .with(user("sec_alice")).param("action", "pickup"))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/game-sessions/" + session.id() + "/puzzles/chest/answer")
                        .with(user("sec_alice")).param("answer", "483920"))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/game-sessions/" + session.id() + "/routes/archive/discoveries/archive-logbook")
                        .with(user("sec_alice")))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/game-sessions/" + session.id() + "/mission-runs").with(user("sec_alice")))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/game-sessions/" + session.id() + "/interactions/storage-cabinet/use-item")
                        .with(user("sec_alice")).param("item", "STORAGE_KEY"))
                .andExpect(status().isForbidden());

        assertSessionUntouched();
    }

    @Test
    void onlySessionCreatorCanStartNewMissionRun() throws Exception {
        mockMvc.perform(post("/game-sessions/" + session.id() + "/mission-runs")
                        .with(user("sec_bob")).with(csrf()))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/game-sessions/" + session.id() + "/mission-runs")
                        .with(user("sec_alice")).with(csrf()))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.number").value(2));
    }

    private void assertSessionUntouched() {
        final GameState state = sharedState.snapshot(session.id(), "sec_alice");
        assertTrue(Game.INITIAL_ROOM_ID.equals(state.currentRoomId()));
        assertTrue(state.completedPuzzleIds().isEmpty());
        assertTrue(state.collectedItems().isEmpty());
        assertFalse(state.exitUnlocked());
        assertTrue(state.attributes().isEmpty());
    }
}