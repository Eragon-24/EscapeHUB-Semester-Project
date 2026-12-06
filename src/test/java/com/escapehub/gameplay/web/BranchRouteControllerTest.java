package com.escapehub.gameplay.web;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.escapehub.gameplay.application.CreateGameSessionService;
import com.escapehub.gameplay.domain.GameSession;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

/** US-036: the HTTP side of the branch routes, including refused access. */
@SpringBootTest
class BranchRouteControllerTest {

    @Autowired
    private WebApplicationContext context;

    @Autowired
    private CreateGameSessionService createService;

    private MockMvc mockMvc;
    private GameSession session;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
        session = createService.createSession("alice");
    }

    private String routesPath() {
        return "/game-sessions/" + session.id() + "/routes";
    }

    private String discoveryPath(final String routeId, final String discoveryId) {
        return routesPath() + "/" + routeId + "/discoveries/" + discoveryId;
    }

    @Test
    void aParticipantSeesTheRoutesWithoutTheHiddenFindings() throws Exception {
        mockMvc.perform(get(routesPath()).with(user("alice")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.routes.length()").value(3))
                .andExpect(jsonPath("$.routes[0].discoveries[0].state").value("AVAILABLE"))
                .andExpect(jsonPath("$.routes[0].discoveries[0].text").value(""))
                .andExpect(jsonPath("$.objectiveCompleted").value(false));
    }

    @Test
    void anAvailableDiscoveryIsAcceptedAndALockedOneIsAConflict() throws Exception {
        mockMvc.perform(post(discoveryPath("archive", "archive-logbook")).with(user("alice")).with(csrf()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("DISCOVERED"));

        mockMvc.perform(post(discoveryPath("archive", "archive-drawer")).with(user("alice")).with(csrf()))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value("LOCKED"));
    }

    @Test
    void accessWithoutPermissionIsRefused() throws Exception {
        mockMvc.perform(get(routesPath()).with(user("mallory")))
                .andExpect(status().isForbidden());
        mockMvc.perform(post(discoveryPath("archive", "archive-logbook")).with(user("mallory")).with(csrf()))
                .andExpect(status().isForbidden());
        mockMvc.perform(post(discoveryPath("archive", "archive-logbook")).with(user("alice")))
                .andExpect(status().isForbidden());
        mockMvc.perform(get(routesPath()))
                .andExpect(status().is3xxRedirection());
    }

    @Test
    void anUnknownDiscoveryIsNotFound() throws Exception {
        mockMvc.perform(post(discoveryPath("archive", "nothing")).with(user("alice")).with(csrf()))
                .andExpect(status().isNotFound());
    }
}
