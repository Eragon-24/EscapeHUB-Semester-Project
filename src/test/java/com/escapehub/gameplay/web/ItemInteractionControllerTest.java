package com.escapehub.gameplay.web;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.escapehub.gameplay.application.GameSessionRepository;
import com.escapehub.gameplay.application.GameStateService;
import com.escapehub.gameplay.application.SessionParticipantsRepository;
import com.escapehub.gameplay.domain.GameSession;
import com.escapehub.gameplay.domain.ItemType;
import com.escapehub.gameplay.domain.SessionParticipants;
import java.time.Instant;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

@SpringBootTest
class ItemInteractionControllerTest {

    @Autowired
    private WebApplicationContext webApplicationContext;

    @Autowired
    private GameSessionRepository sessionRepository;

    @Autowired
    private SessionParticipantsRepository participantsRepository;

    @Autowired
    private GameStateService gameStateService;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(webApplicationContext)
                .apply(springSecurity())
                .build();
    }

    @Test
    void participantCanUseCollectedItemAndInspectUpdatedInteraction() throws Exception {
        final UUID sessionId = UUID.randomUUID();
        final String joinCode = "RSTVWX";
        sessionRepository.save(new GameSession(sessionId, joinCode, "alice", Instant.now()));
        participantsRepository.save(new SessionParticipants(sessionId, "alice"));

        gameStateService.enterGame(joinCode, "alice");
        gameStateService.completePuzzle(
                joinCode, "alice", "storage-puzzle", Set.of(ItemType.STORAGE_KEY));

        mockMvc.perform(post("/game-sessions/{sessionId}/interactions/{interactionId}/use-item",
                        sessionId, "storage-cabinet")
                        .with(user("alice"))
                        .with(csrf())
                        .param("item", "STORAGE_KEY"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accepted").value(true))
                .andExpect(jsonPath("$.status").value("ACCEPTED"));

        mockMvc.perform(get("/game-sessions/{sessionId}/interactions", sessionId)
                        .with(user("alice")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value("storage-cabinet"))
                .andExpect(jsonPath("$[0].completed").value(true));
    }

    @Test
    void nonParticipantIsForbiddenFromUsingItem() throws Exception {
        final UUID sessionId = UUID.randomUUID();
        final String joinCode = "YZABCD";
        sessionRepository.save(new GameSession(sessionId, joinCode, "alice", Instant.now()));
        participantsRepository.save(new SessionParticipants(sessionId, "alice"));

        mockMvc.perform(post("/game-sessions/{sessionId}/interactions/{interactionId}/use-item",
                        sessionId, "storage-cabinet")
                        .with(user("outsider"))
                        .with(csrf())
                        .param("item", "STORAGE_KEY"))
                .andExpect(status().isForbidden());
    }
}