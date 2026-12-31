package com.escapehub.gameplay;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.escapehub.gameplay.application.CreateGameSessionService;
import com.escapehub.gameplay.application.JoinGameSessionService;
import com.escapehub.gameplay.application.SessionParticipantsRepository;
import com.escapehub.gameplay.domain.GameSession;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

/**
 * Verifies the host-only end-session button/endpoint lifecycle and upgraded public/room UI pages.
 */
@SpringBootTest
class EndGameSessionIntegrationTest {

    @Autowired
    private WebApplicationContext context;

    @Autowired
    private CreateGameSessionService createSessionService;

    @Autowired
    private JoinGameSessionService joinSessionService;

    @Autowired
    private SessionParticipantsRepository participantsRepository;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context)
                .apply(springSecurity())
                .build();
    }

    @Test
    void hostCanSeeEndButtonAndTerminateSession() throws Exception {
        final GameSession session = createSessionService.createSession("end_alice");
        joinSessionService.joinSession(session.joinCode(), "end_bob");

        mockMvc.perform(get("/multiplayer-room")
                        .param("session", session.joinCode())
                        .with(user("end_alice")))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("id=\"end-session-button\"")))
                .andExpect(content().string(containsString("Τερματισμός συνεδρίας")));

        mockMvc.perform(post("/game-sessions/{joinCode}/end", session.joinCode())
                        .with(user("end_alice"))
                        .with(csrf()))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/multiplayer-room"))
                .andExpect(flash().attribute("sessionLeft", true))
                .andExpect(flash().attributeExists("endSessionMessage"));

        assertFalse(participantsRepository.findBySessionId(session.id()).orElseThrow().isActive());
        assertThrows(
                IllegalStateException.class,
                () -> joinSessionService.joinSession(session.joinCode(), "end_charlie"));

        // Ending an already terminated session reports an error cleanly
        mockMvc.perform(post("/game-sessions/{joinCode}/end", session.joinCode())
                        .with(user("end_alice"))
                        .with(csrf()))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/multiplayer-room"))
                .andExpect(flash().attributeExists("endSessionErrorMessage"));
    }

    @Test
    void nonCreatorTeammateCannotSeeEndButtonOrTerminateSession() throws Exception {
        final GameSession session = createSessionService.createSession("end_host");
        joinSessionService.joinSession(session.joinCode(), "end_member");

        mockMvc.perform(get("/multiplayer-room")
                        .param("session", session.joinCode())
                        .with(user("end_member")))
                .andExpect(status().isOk())
                .andExpect(content().string(not(containsString("id=\"end-session-button\""))));

        mockMvc.perform(post("/game-sessions/{joinCode}/end", session.joinCode())
                        .with(user("end_member"))
                        .with(csrf()))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/multiplayer-room"))
                .andExpect(flash().attributeExists("endSessionErrorMessage"));

        assertTrue(participantsRepository.findBySessionId(session.id()).orElseThrow().isActive());
    }

    @Test
    void outsiderCannotTerminateAnotherTeamsSession() throws Exception {
        final GameSession session = createSessionService.createSession("end_owner");
        joinSessionService.joinSession(session.joinCode(), "end_teammate");

        mockMvc.perform(post("/game-sessions/{joinCode}/end", session.joinCode())
                        .with(user("end_intruder"))
                        .with(csrf()))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/multiplayer-room"))
                .andExpect(flash().attributeExists("endSessionErrorMessage"));

        assertTrue(participantsRepository.findBySessionId(session.id()).orElseThrow().isActive());
    }

    @Test
    void upgradedPublicUiPagesRenderSuccessfully() throws Exception {
        mockMvc.perform(get("/"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("The Abandoned Laboratory")));

        mockMvc.perform(get("/login"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Πρόσβαση Ερευνητή")));

        mockMvc.perform(get("/register"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Δημιουργία λογαριασμού")));
    }
}