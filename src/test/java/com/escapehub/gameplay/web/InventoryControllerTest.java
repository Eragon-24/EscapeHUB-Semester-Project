package com.escapehub.gameplay.web;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.escapehub.gameplay.application.CreateGameSessionService;
import com.escapehub.gameplay.application.JoinGameSessionService;
import com.escapehub.gameplay.application.MissionRunRepository;
import com.escapehub.gameplay.application.SharedStateService;
import com.escapehub.gameplay.domain.GameSession;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

/** Exercises the inventory endpoint through the real Spring Security filter chain. */
@SpringBootTest
class InventoryControllerTest {

    @Autowired
    private WebApplicationContext context;

    @Autowired
    private CreateGameSessionService createService;

    @Autowired
    private JoinGameSessionService joinService;

    @Autowired
    private SharedStateService sharedState;

    @Autowired
    private MissionRunRepository missionRuns;

    private MockMvc mockMvc;
    private GameSession session;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
        session = createService.createSession("inv_alice");
        joinService.joinSession(session.joinCode(), "inv_bob");
    }

    private String inventoryPath(final UUID sessionId) {
        return "/game-sessions/" + sessionId + "/inventory";
    }

    @Test
    void participantsSeeTheCollectedItemsOfTheirSession() throws Exception {
        sharedState.interact(session.id(), "inv_alice", "lab-notebook", "pickup");

        mockMvc.perform(get(inventoryPath(session.id())).with(user("inv_bob")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.sessionId").value(session.id().toString()))
                .andExpect(jsonPath("$.count").value(1))
                .andExpect(jsonPath("$.items[0].id").value("lab-notebook"))
                .andExpect(jsonPath("$.items[0].displayName").value("Laboratory notebook"))
                .andExpect(jsonPath("$.items[0].kind").value("ROOM_ITEM"));
    }

    @Test
    void anotherSessionsInventoryIsEmptyAndNotReadableByOutsiders() throws Exception {
        final GameSession other = createService.createSession("inv_carol");
        sharedState.interact(session.id(), "inv_alice", "lab-notebook", "pickup");

        mockMvc.perform(get(inventoryPath(other.id())).with(user("inv_carol")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.count").value(0));
        mockMvc.perform(get(inventoryPath(session.id())).with(user("inv_carol")))
                .andExpect(status().isForbidden());
    }

    @Test
    void inventoryOfASpecificRunBelongsToItsSessionAndIsOnlyForItsParticipants() throws Exception {
        final GameSession other = createService.createSession("inv_dave");
        sharedState.interact(session.id(), "inv_alice", "lab-notebook", "pickup");
        sharedState.snapshot(other.id(), "inv_dave");
        final UUID runId = missionRuns.findActiveBySessionId(session.id()).orElseThrow().id();
        final UUID otherRunId = missionRuns.findActiveBySessionId(other.id()).orElseThrow().id();
        final String runPath = "/game-sessions/" + session.id() + "/mission-runs/" + runId + "/inventory";

        mockMvc.perform(get(runPath).with(user("inv_bob")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.missionRunId").value(runId.toString()))
                .andExpect(jsonPath("$.count").value(1));
        mockMvc.perform(get("/game-sessions/" + session.id() + "/mission-runs/" + otherRunId + "/inventory")
                        .with(user("inv_bob")))
                .andExpect(status().isNotFound());
        mockMvc.perform(get(runPath).with(user("inv_dave")))
                .andExpect(status().isForbidden());
    }

    @Test
    void unknownSessionIsNotFound() throws Exception {
        mockMvc.perform(get(inventoryPath(UUID.randomUUID())).with(user("inv_alice")))
                .andExpect(status().isNotFound());
    }

    @Test
    void anonymousVisitorIsSentToLogin() throws Exception {
        mockMvc.perform(get(inventoryPath(session.id())))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/login"));
    }
}
