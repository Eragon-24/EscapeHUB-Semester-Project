package com.escapehub.gameplay.web;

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

/** Exercises the mission-run endpoints through the real Spring Security filter chain. */
@SpringBootTest
class MissionRunControllerTest {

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
        session = createService.createSession("run_alice");
        joinService.joinSession(session.joinCode(), "run_bob");
    }

    private String runsPath(final UUID sessionId) {
        return "/game-sessions/" + sessionId + "/mission-runs";
    }

    @Test
    void creatorStartsANewRunWithItsOwnEmptyInventoryAndTheOldRunStaysReadable() throws Exception {
        sharedState.interact(session.id(), "run_alice", "lab-notebook", "pickup");
        final UUID firstRunId = missionRuns.findActiveBySessionId(session.id()).orElseThrow().id();

        mockMvc.perform(post(runsPath(session.id())).with(user("run_alice")).with(csrf()))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.number").value(2))
                .andExpect(jsonPath("$.status").value("ACTIVE"))
                .andExpect(jsonPath("$.sessionId").value(session.id().toString()));

        mockMvc.perform(get("/game-sessions/" + session.id() + "/inventory").with(user("run_bob")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.count").value(0));
        mockMvc.perform(get(runsPath(session.id()) + "/" + firstRunId + "/inventory").with(user("run_bob")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.count").value(1));
        mockMvc.perform(get(runsPath(session.id())).with(user("run_bob")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].status").value("COMPLETED"))
                .andExpect(jsonPath("$[1].status").value("ACTIVE"));
    }

    @Test
    void onlyTheCreatorCanStartARun() throws Exception {
        mockMvc.perform(post(runsPath(session.id())).with(user("run_bob")).with(csrf()))
                .andExpect(status().isForbidden());
        mockMvc.perform(post(runsPath(session.id())).with(user("run_mallory")).with(csrf()))
                .andExpect(status().isForbidden());
    }

    @Test
    void outsidersCannotListTheRunsOfASession() throws Exception {
        mockMvc.perform(get(runsPath(session.id())).with(user("run_mallory")))
                .andExpect(status().isForbidden());
    }

    @Test
    void unknownSessionIsNotFoundAndAnonymousVisitorsAreSentToLogin() throws Exception {
        mockMvc.perform(post(runsPath(UUID.randomUUID())).with(user("run_alice")).with(csrf()))
                .andExpect(status().isNotFound());
        mockMvc.perform(get(runsPath(session.id())))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/login"));
    }

    @Test
    void startingARunWithoutCsrfTokenIsRefused() throws Exception {
        mockMvc.perform(post(runsPath(session.id())).with(user("run_alice")))
                .andExpect(status().isForbidden());
    }
}
