package com.escapehub.acceptance;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.escapehub.gameplay.application.CreateGameSessionService;
import com.escapehub.gameplay.application.JoinGameSessionService;
import com.escapehub.gameplay.domain.GameSession;
import com.escapehub.puzzle.application.PuzzleFactProvider;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

/**
 * Scenario 4: a player who sends backend requests directly, without the browser, cannot skip an unlock rule.
 * Every request goes through the real security filter chain and the real services.
 */
@SpringBootTest
class UnlockBypassScenarioTest {

    @Autowired
    private WebApplicationContext context;

    @Autowired
    private CreateGameSessionService createService;

    @Autowired
    private JoinGameSessionService joinService;

    @MockitoBean(name = "puzzleFactProvider")
    private PuzzleFactProvider facts;

    private MockMvc mockMvc;
    private GameSession session;
    private String base;

    @BeforeEach
    void setUp() throws Exception {
        mockMvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
        org.mockito.Mockito.when(facts.sourceName()).thenReturn("Bypass scenario provider");
        session = createService.createSession("bypass_alice");
        joinService.joinSession(session.joinCode(), "bypass_bob");
        mockMvc.perform(post("/game-sessions/" + session.joinCode() + "/game")
                        .with(user("bypass_alice")).with(csrf()))
                .andExpect(status().isOk());
        base = "/game-sessions/" + session.id();
    }

    private void assertStillLocked() throws Exception {
        mockMvc.perform(get("/game-sessions/" + session.joinCode() + "/game").with(user("bypass_bob")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.exitUnlocked").value(false))
                .andExpect(jsonPath("$.status").value("IN_PROGRESS"))
                .andExpect(jsonPath("$.activeStageIds.length()").value(0));
        mockMvc.perform(get(base + "/mission").with(user("bypass_bob")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("IN_PROGRESS"));
    }

    private void solveControlPanel() throws Exception {
        mockMvc.perform(post(base + "/puzzles/control-panel/actions/switch-on")
                        .with(user("bypass_alice")).with(csrf()))
                .andExpect(status().isOk());
        mockMvc.perform(post(base + "/puzzles/control-panel/actions/turn-valve")
                        .with(user("bypass_bob")).with(csrf()))
                .andExpect(status().isOk());
        mockMvc.perform(post(base + "/puzzles/control-panel/actions/inspect")
                        .with(user("bypass_alice")).with(csrf()))
                .andExpect(status().isOk());
    }

    private void explore(final String player, final String route, final String discovery) throws Exception {
        mockMvc.perform(post(base + "/routes/" + route + "/discoveries/" + discovery)
                        .with(user(player)).with(csrf()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("DISCOVERED"));
    }

    @Test
    void completingTheMissionDirectlyBeforeAnythingWasDoneIsRefused() throws Exception {
        mockMvc.perform(post(base + "/mission/complete").with(user("bypass_alice")).with(csrf()))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.outcome").value("REQUIREMENTS_NOT_MET"))
                .andExpect(jsonPath("$.mission.missingRequirements.length()").value(2));

        assertStillLocked();
    }

    @Test
    void forgedStateWritesCannotUnlockTheExitOrCompleteTheMission() throws Exception {
        for (final String key : new String[] {
            "game.exitUnlocked", "game.status", "progress.objective.final", "progress.stages.exit"}) {
            mockMvc.perform(post(base + "/state").with(user("bypass_alice")).with(csrf())
                            .param("key", key).param("value", "true"))
                    .andExpect(status().isBadRequest());
        }
        mockMvc.perform(post(base + "/state").with(user("bypass_alice")).with(csrf())
                        .param("key", "game.status").param("value", "COMPLETED"))
                .andExpect(status().isBadRequest());

        mockMvc.perform(post(base + "/mission/complete").with(user("bypass_alice")).with(csrf()))
                .andExpect(status().isConflict());
        assertStillLocked();
    }

    @Test
    void theExitDoorStaysLockedWithoutTheKeyThatTheChestGives() throws Exception {
        mockMvc.perform(post(base + "/interactions/lab-exit-door/use-item")
                        .with(user("bypass_alice")).with(csrf())
                        .param("item", "LAB_KEY"))
                .andExpect(jsonPath("$.accepted").value(false));

        assertStillLocked();
    }

    @Test
    void aWrongChestCodeDoesNotUnlockAnything() throws Exception {
        mockMvc.perform(post(base + "/puzzles/chest/answer").with(user("bypass_alice")).with(csrf())
                        .param("answer", "000000"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("REJECTED"));

        assertStillLocked();
    }

    @Test
    void unlockingTheExitWithoutTheFinalObjectiveDoesNotCompleteTheMission() throws Exception {
        mockMvc.perform(post(base + "/puzzles/chest/answer").with(user("bypass_alice")).with(csrf())
                        .param("answer", ScenarioStack.CHEST_CODE))
                .andExpect(jsonPath("$.status").value("ACCEPTED"));

        explore("bypass_alice", "archive", "archive-logbook");
        explore("bypass_bob", "chemistry", "chemistry-residue");
        explore("bypass_alice", "power", "power-fuse-box");
        explore("bypass_bob", "archive", "archive-drawer");
        explore("bypass_alice", "power", "power-security-log");
        solveControlPanel();

        mockMvc.perform(get("/game-sessions/" + session.joinCode() + "/game").with(user("bypass_bob")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.exitUnlocked").value(true));

        mockMvc.perform(post(base + "/mission/complete").with(user("bypass_bob")).with(csrf()))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.outcome").value("REQUIREMENTS_NOT_MET"))
                .andExpect(jsonPath("$.mission.missingRequirements.length()").value(1))
                .andExpect(jsonPath("$.mission.missingRequirements[0]").value("FINAL_OBJECTIVE"));
        mockMvc.perform(get(base + "/mission").with(user("bypass_bob")))
                .andExpect(jsonPath("$.status").value("IN_PROGRESS"));
    }

    @Test
    void outsidersAndRequestsWithoutACsrfTokenChangeNothing() throws Exception {
        mockMvc.perform(post(base + "/mission/complete").with(user("mallory")).with(csrf()))
                .andExpect(status().isForbidden());
        mockMvc.perform(post(base + "/puzzles/chest/answer").with(user("mallory")).with(csrf())
                        .param("answer", ScenarioStack.CHEST_CODE))
                .andExpect(status().isForbidden());
        mockMvc.perform(post(base + "/puzzles/chest/answer").with(user("bypass_alice"))
                        .param("answer", ScenarioStack.CHEST_CODE))
                .andExpect(status().isForbidden());
        mockMvc.perform(post(base + "/mission/complete").with(user("bypass_alice")))
                .andExpect(status().isForbidden());

        assertStillLocked();
    }
}
