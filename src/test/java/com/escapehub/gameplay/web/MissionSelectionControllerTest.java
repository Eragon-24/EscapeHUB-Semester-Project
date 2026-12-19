package com.escapehub.gameplay.web;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.escapehub.gameplay.application.CreateGameSessionService;
import com.escapehub.gameplay.application.JoinGameSessionService;
import com.escapehub.gameplay.application.SharedStateService;
import com.escapehub.gameplay.domain.GameSession;
import com.escapehub.mission.application.MissionCatalog;
import com.escapehub.mission.domain.MissionDefinition;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

/** US-048: the mission catalog and the choice of the mission through the real Spring Security filter chain. */
@SpringBootTest
class MissionSelectionControllerTest {

    @Autowired
    private WebApplicationContext context;

    @Autowired
    private CreateGameSessionService createService;

    @Autowired
    private JoinGameSessionService joinService;

    @Autowired
    private SharedStateService sharedState;

    @Autowired
    private MissionCatalog catalog;

    private MockMvc mockMvc;
    private GameSession session;
    private String first;
    private String second;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
        session = createService.createSession("sel_alice");
        joinService.joinSession(session.joinCode(), "sel_bob");
        final List<String> ids = catalog.findAll().stream().map(MissionDefinition::id).toList();
        first = ids.get(0);
        second = ids.get(1);
    }

    private String path() {
        return "/game-sessions/" + session.id() + "/mission-selection";
    }

    @Test
    void theCatalogListsEveryConfiguredMission() throws Exception {
        mockMvc.perform(get("/missions").with(user("sel_alice")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(catalog.findAll().size()))
                .andExpect(jsonPath("$[0].id").value(first))
                .andExpect(jsonPath("$[1].id").value(second))
                .andExpect(jsonPath("$[1].name").isNotEmpty());
    }

    @Test
    void theCreatorChoosesAndTheOtherMemberSeesTheSameMission() throws Exception {
        mockMvc.perform(post(path()).with(user("sel_alice")).with(csrf()).param("missionId", second))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.selectedMissionId").value(second))
                .andExpect(jsonPath("$.canSelect").value(true));

        mockMvc.perform(get(path()).with(user("sel_bob")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.selectedMissionId").value(second))
                .andExpect(jsonPath("$.canSelect").value(false))
                .andExpect(jsonPath("$.missions[1].selected").value(true))
                .andExpect(jsonPath("$.missions[0].selected").value(false));
    }

    @Test
    void aMemberWhoIsNotTheCreatorCannotChoose() throws Exception {
        mockMvc.perform(post(path()).with(user("sel_bob")).with(csrf()).param("missionId", second))
                .andExpect(status().isForbidden());
        mockMvc.perform(post(path()).with(user("sel_mallory")).with(csrf()).param("missionId", second))
                .andExpect(status().isForbidden());
        mockMvc.perform(get(path()).with(user("sel_mallory")))
                .andExpect(status().isForbidden());
        mockMvc.perform(get(path()).with(user("sel_alice")))
                .andExpect(jsonPath("$.selectedMissionId").doesNotExist());
    }

    @Test
    void anUnknownMissionOrSessionIsNotFoundAndABlankMissionIsABadRequest() throws Exception {
        mockMvc.perform(post(path()).with(user("sel_alice")).with(csrf()).param("missionId", "no-such-mission"))
                .andExpect(status().isNotFound());
        mockMvc.perform(post("/game-sessions/" + UUID.randomUUID() + "/mission-selection")
                        .with(user("sel_alice")).with(csrf()).param("missionId", second))
                .andExpect(status().isNotFound());
        mockMvc.perform(post(path()).with(user("sel_alice")).with(csrf()).param("missionId", " "))
                .andExpect(status().isBadRequest());
    }

    @Test
    void aRunInProgressIsAConflictAndKeepsItsMission() throws Exception {
        sharedState.interact(session.id(), "sel_alice", "lab-notebook", "pickup");

        mockMvc.perform(post(path()).with(user("sel_alice")).with(csrf()).param("missionId", second))
                .andExpect(status().isConflict());

        mockMvc.perform(get(path()).with(user("sel_bob")))
                .andExpect(jsonPath("$.selectedMissionId").value(first))
                .andExpect(jsonPath("$.inProgress").value(true))
                .andExpect(jsonPath("$.completed").value(false));
    }

    @Test
    void requestsWithoutLoginOrWithoutCsrfTokenAreRefused() throws Exception {
        mockMvc.perform(get("/missions")).andExpect(status().is3xxRedirection());
        mockMvc.perform(get(path())).andExpect(status().is3xxRedirection());
        mockMvc.perform(post(path()).with(user("sel_alice")).param("missionId", second))
                .andExpect(status().isForbidden());
    }
}
