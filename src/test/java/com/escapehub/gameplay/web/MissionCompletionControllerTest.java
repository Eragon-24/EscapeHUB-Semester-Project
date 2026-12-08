package com.escapehub.gameplay.web;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.escapehub.gameplay.application.CreateGameSessionService;
import com.escapehub.gameplay.application.GameStateService;
import com.escapehub.gameplay.application.JoinGameSessionService;
import com.escapehub.gameplay.domain.GameSession;
import com.escapehub.gameplay.domain.ItemType;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

/** US-038: the HTTP side of the mission completion, valid and invalid. */
@SpringBootTest
class MissionCompletionControllerTest {

    @Autowired
    private WebApplicationContext context;

    @Autowired
    private CreateGameSessionService createService;

    @Autowired
    private JoinGameSessionService joinService;

    @Autowired
    private GameStateService gameStates;

    private MockMvc mockMvc;
    private GameSession session;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
        session = createService.createSession("alice");
        joinService.joinSession(session.joinCode(), "bob");
    }

    private String missionPath() {
        return "/game-sessions/" + session.id() + "/mission";
    }

    private void meetEveryCondition() throws Exception {
        mockMvc.perform(get(missionPath()).with(user("alice"))).andExpect(status().isOk());
        gameStates.completePuzzle(session.joinCode(), "alice", "chest", Set.of(ItemType.LAB_KEY));
        mockMvc.perform(post("/game-sessions/" + session.id() + "/puzzles/control-panel/actions/switch-on")
                        .with(user("alice")).with(csrf()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ACCEPTED"));
        mockMvc.perform(post("/game-sessions/" + session.id() + "/puzzles/control-panel/actions/turn-valve")
                        .with(user("alice")).with(csrf()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ACCEPTED"));
        mockMvc.perform(post("/game-sessions/" + session.id() + "/puzzles/control-panel/actions/inspect")
                        .with(user("alice")).with(csrf()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("WAITING_FOR_PLAYERS"));
        mockMvc.perform(post("/game-sessions/" + session.id() + "/puzzles/control-panel/actions/inspect")
                        .with(user("bob")).with(csrf()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("COMPLETED"));
        for (final String discovery : List.of(
                "archive-logbook", "chemistry-residue", "power-fuse-box",
                "archive-drawer", "chemistry-formula", "power-security-log")) {
            final String route = discovery.substring(0, discovery.indexOf('-'));
            mockMvc.perform(post("/game-sessions/" + session.id() + "/routes/" + route + "/discoveries/"
                            + discovery).with(user("alice")).with(csrf()))
                    .andExpect(status().isOk());
        }
    }

    @Test
    void aNewMissionIsInProgressAndListsWhatIsMissing() throws Exception {
        mockMvc.perform(get(missionPath()).with(user("alice")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("IN_PROGRESS"))
                .andExpect(jsonPath("$.startedAt").isNotEmpty())
                .andExpect(jsonPath("$.completedAt").doesNotExist())
                .andExpect(jsonPath("$.durationSeconds").doesNotExist())
                .andExpect(jsonPath("$.missingRequirements.length()").value(2));
    }

    @Test
    void completingTooEarlyIsAConflictAndChangesNothing() throws Exception {
        mockMvc.perform(post(missionPath() + "/complete").with(user("alice")).with(csrf()))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.outcome").value("REQUIREMENTS_NOT_MET"))
                .andExpect(jsonPath("$.mission.status").value("IN_PROGRESS"));

        mockMvc.perform(get(missionPath()).with(user("alice")))
                .andExpect(jsonPath("$.status").value("IN_PROGRESS"));
    }

    @Test
    void completingWhenTheConditionsAreMetRecordsItOnceAndASecondAttemptIsAConflict() throws Exception {
        meetEveryCondition();

        mockMvc.perform(post(missionPath() + "/complete").with(user("bob-not-yet")).with(csrf()))
                .andExpect(status().isForbidden());
        mockMvc.perform(post(missionPath() + "/complete").with(user("alice")).with(csrf()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.outcome").value("COMPLETED"))
                .andExpect(jsonPath("$.mission.status").value("COMPLETED"))
                .andExpect(jsonPath("$.mission.completedAt").isNotEmpty())
                .andExpect(jsonPath("$.mission.durationSeconds").isNumber())
                .andExpect(jsonPath("$.mission.missingRequirements.length()").value(0));

        mockMvc.perform(post(missionPath() + "/complete").with(user("alice")).with(csrf()))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.outcome").value("ALREADY_COMPLETED"));
        mockMvc.perform(get(missionPath()).with(user("alice")))
                .andExpect(jsonPath("$.status").value("COMPLETED"));
    }

    @Test
    void accessWithoutPermissionIsRefused() throws Exception {
        mockMvc.perform(get(missionPath()).with(user("mallory")))
                .andExpect(status().isForbidden());
        mockMvc.perform(post(missionPath() + "/complete").with(user("mallory")).with(csrf()))
                .andExpect(status().isForbidden());
        mockMvc.perform(post(missionPath() + "/complete").with(user("alice")))
                .andExpect(status().isForbidden());
        mockMvc.perform(get(missionPath()))
                .andExpect(status().is3xxRedirection());
    }

    @Test
    void anUnknownSessionIsNotFound() throws Exception {
        mockMvc.perform(get("/game-sessions/" + UUID.randomUUID() + "/mission").with(user("alice")))
                .andExpect(status().isNotFound());
        mockMvc.perform(post("/game-sessions/" + UUID.randomUUID() + "/mission/complete")
                        .with(user("alice")).with(csrf()))
                .andExpect(status().isNotFound());
    }

    @Test
    void afterTheCompletionEveryChangeIsAConflictButReadingStillWorks() throws Exception {
        meetEveryCondition();
        mockMvc.perform(post(missionPath() + "/complete").with(user("alice")).with(csrf()))
                .andExpect(status().isOk());

        mockMvc.perform(post("/game-sessions/" + session.id() + "/state").param("key", "note")
                        .param("value", "x").with(user("alice")).with(csrf()))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error").isNotEmpty());
        mockMvc.perform(post("/game-sessions/" + session.id() + "/routes/archive/discoveries/archive-logbook")
                        .with(user("alice")).with(csrf()))
                .andExpect(status().isConflict());
        mockMvc.perform(post("/game-sessions/" + session.id() + "/puzzles/control-panel/actions/switch-on")
                        .with(user("alice")).with(csrf()))
                .andExpect(status().isConflict());

        mockMvc.perform(get("/game-sessions/" + session.joinCode() + "/game").with(user("alice")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("COMPLETED"));
        mockMvc.perform(get("/game-sessions/" + session.id() + "/inventory").with(user("alice")))
                .andExpect(status().isOk());
        mockMvc.perform(get(missionPath()).with(user("alice")))
                .andExpect(jsonPath("$.status").value("COMPLETED"));
    }
}
