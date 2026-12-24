package com.escapehub.gameplay.web;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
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
import com.jayway.jsonpath.JsonPath;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

/**
 * US-041: End-to-end backend acceptance flows and concurrent multi-player action tests
 * executed through the real Spring Security filter chain.
 */
@SpringBootTest
class BackendAcceptanceFlowIntegrationTest {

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

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
        org.mockito.Mockito.when(facts.sourceName()).thenReturn("Acceptance test provider");
    }

    @Test
    void completeCooperativeMissionFlowAcrossEndpoints() throws Exception {
        final MvcResult createResult = mockMvc.perform(post("/game-sessions")
                        .with(user("flow_alice")).with(csrf()))
                .andExpect(status().is3xxRedirection())
                .andReturn();
        final String joinCode = (String) createResult.getFlashMap().get("createdSessionCode");
        final String createdSessionId = (String) createResult.getFlashMap().get("createdSessionId");
        assertNotNull(joinCode);
        assertNotNull(createdSessionId);
        final UUID sessionId = UUID.fromString(createdSessionId);

        mockMvc.perform(post("/game-sessions/join")
                        .with(user("flow_bob")).with(csrf())
                        .param("joinCode", joinCode))
                .andExpect(status().is3xxRedirection());

        mockMvc.perform(get("/game-sessions/" + joinCode + "/game").with(user("flow_bob")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.currentRoomId").value(Game.INITIAL_ROOM_ID))
                .andExpect(jsonPath("$.exitUnlocked").value(false));

        mockMvc.perform(post("/game-sessions/" + sessionId + "/objects/lab-notebook/interactions")
                        .with(user("flow_alice")).with(csrf())
                        .param("action", "pickup"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.key").value("inventory.lab-notebook"));

        mockMvc.perform(get("/game-sessions/" + sessionId + "/inventory").with(user("flow_bob")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.count").value(1));

        mockMvc.perform(post("/game-sessions/" + sessionId + "/puzzles/control-panel/actions/switch-on")
                        .with(user("flow_alice")).with(csrf()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ACCEPTED"));
        mockMvc.perform(post("/game-sessions/" + sessionId + "/puzzles/control-panel/actions/turn-valve")
                        .with(user("flow_bob")).with(csrf()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ACCEPTED"));
        mockMvc.perform(post("/game-sessions/" + sessionId + "/puzzles/control-panel/actions/inspect")
                        .with(user("flow_alice")).with(csrf()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("COMPLETED"));

        mockMvc.perform(post("/game-sessions/" + sessionId + "/puzzles/chest/answer")
                        .with(user("flow_bob")).with(csrf())
                        .param("answer", "483920"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ACCEPTED"));

        mockMvc.perform(get("/api/v1/game-sessions/" + sessionId + "/puzzle-progress").with(user("flow_alice")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalPuzzles").value(9))
                .andExpect(jsonPath("$.solvedCount").value(2));

        mockMvc.perform(get("/game-sessions/" + joinCode + "/game").with(user("flow_alice")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.exitUnlocked").value(false));

        exploreDiscovery(sessionId, "flow_alice", "archive", "archive-logbook");
        exploreDiscovery(sessionId, "flow_bob", "chemistry", "chemistry-residue");
        exploreDiscovery(sessionId, "flow_alice", "power", "power-fuse-box");
        exploreDiscovery(sessionId, "flow_bob", "archive", "archive-drawer");
        exploreDiscovery(sessionId, "flow_alice", "chemistry", "chemistry-formula");

        mockMvc.perform(post("/game-sessions/" + sessionId + "/routes/power/discoveries/power-security-log")
                        .with(user("flow_bob")).with(csrf()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("DISCOVERED"))
                .andExpect(jsonPath("$.objectiveCompleted").value(true));

        mockMvc.perform(get("/game-sessions/" + joinCode + "/game").with(user("flow_alice")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.exitUnlocked").value(true));

        mockMvc.perform(get("/game-sessions/" + sessionId + "/routes").with(user("flow_alice")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.objectiveFound").value(3))
                .andExpect(jsonPath("$.objectiveRequired").value(3))
                .andExpect(jsonPath("$.objectiveCompleted").value(true));
    }

    @Test
    void concurrentPuzzleAnswerSubmissionAcceptsExactlyOnceAndBroadcastsOnce() throws Exception {
        final GameSession session = createTwoPlayerSession("conc_puzzle_alice", "conc_puzzle_bob");
        final List<SharedStateUpdate> updates = Collections.synchronizedList(new ArrayList<>());
        channel.subscribe(session.id(), updates::add);

        final List<String> statuses = runConcurrently(
                () -> submitChestAnswer(session.id(), "conc_puzzle_alice"),
                () -> submitChestAnswer(session.id(), "conc_puzzle_bob"));

        assertEquals(1, statuses.stream().filter("ACCEPTED"::equals).count());
        assertEquals(1, statuses.stream().filter("ALREADY_SOLVED"::equals).count());
        assertEquals(List.of("progress.puzzles.chest", "progress.items.LAB_KEY"),
                updates.stream().map(SharedStateUpdate::key).toList());
        final GameState finalState = sharedState.snapshot(session.id(), "conc_puzzle_alice");
        assertTrue(finalState.completedPuzzleIds().contains("chest"));
        assertFalse(finalState.exitUnlocked());
    }

    @Test
    void concurrentObjectPickupAllowsExactlyOneWinnerAndKeepsSingleInventoryEntry() throws Exception {
        final GameSession session = createTwoPlayerSession("conc_item_alice", "conc_item_bob");

        final List<Integer> httpStatuses = runConcurrently(
                () -> pickupLabNotebook(session.id(), "conc_item_alice"),
                () -> pickupLabNotebook(session.id(), "conc_item_bob"));

        assertEquals(1, httpStatuses.stream().filter(code -> code == 200).count());
        assertEquals(1, httpStatuses.stream().filter(code -> code == 400).count());
        mockMvc.perform(get("/game-sessions/" + session.id() + "/inventory").with(user("conc_item_alice")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.count").value(1));
    }

    @Test
    void concurrentIndependentBranchDiscoveriesPreserveBothWithoutLostUpdates() throws Exception {
        final GameSession session = createTwoPlayerSession("conc_route_alice", "conc_route_bob");

        final List<String> statuses = runConcurrently(
                () -> exploreAndReadStatus(session.id(), "conc_route_alice", "archive", "archive-logbook"),
                () -> exploreAndReadStatus(session.id(), "conc_route_bob", "chemistry", "chemistry-residue"));

        assertEquals(List.of("DISCOVERED", "DISCOVERED"), statuses);
        mockMvc.perform(get("/game-sessions/" + session.id() + "/routes").with(user("conc_route_alice")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.routes[0].discoveries[0].state").value("DISCOVERED"))
                .andExpect(jsonPath("$.routes[0].discoveries[1].state").value("AVAILABLE"))
                .andExpect(jsonPath("$.routes[1].discoveries[0].state").value("DISCOVERED"))
                .andExpect(jsonPath("$.routes[1].discoveries[1].state").value("AVAILABLE"));
    }

    @Test
    void concurrentDuplicateBranchDiscoveryRecordsAndBroadcastsExactlyOnce() throws Exception {
        final GameSession session = createTwoPlayerSession("conc_dup_alice", "conc_dup_bob");
        final List<SharedStateUpdate> updates = Collections.synchronizedList(new ArrayList<>());
        channel.subscribe(session.id(), updates::add);

        final List<String> statuses = runConcurrently(
                () -> exploreAndReadStatus(session.id(), "conc_dup_alice", "power", "power-fuse-box"),
                () -> exploreAndReadStatus(session.id(), "conc_dup_bob", "power", "power-fuse-box"));

        assertEquals(1, statuses.stream().filter("DISCOVERED"::equals).count());
        assertEquals(1, statuses.stream().filter("ALREADY_DISCOVERED"::equals).count());
        assertEquals(1, updates.stream()
                .filter(update -> "progress.routes.power-fuse-box".equals(update.key()))
                .count());
    }

    private GameSession createTwoPlayerSession(final String playerA, final String playerB) throws Exception {
        final GameSession session = createService.createSession(playerA);
        joinService.joinSession(session.joinCode(), playerB);
        mockMvc.perform(post("/game-sessions/" + session.joinCode() + "/game")
                        .with(user(playerA)).with(csrf()))
                .andExpect(status().isOk());
        return session;
    }

    private void exploreDiscovery(
            final UUID sessionId, final String player, final String routeId, final String discoveryId)
            throws Exception {
        mockMvc.perform(post("/game-sessions/" + sessionId + "/routes/" + routeId + "/discoveries/" + discoveryId)
                        .with(user(player)).with(csrf()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("DISCOVERED"));
    }

    private String submitChestAnswer(final UUID sessionId, final String player) throws Exception {
        final MvcResult result = mockMvc.perform(post("/game-sessions/" + sessionId + "/puzzles/chest/answer")
                        .with(user(player)).with(csrf())
                        .param("answer", "483920"))
                .andExpect(status().isOk())
                .andReturn();
        return JsonPath.read(result.getResponse().getContentAsString(), "$.status");
    }

    private int pickupLabNotebook(final UUID sessionId, final String player) throws Exception {
        return mockMvc.perform(post("/game-sessions/" + sessionId + "/objects/lab-notebook/interactions")
                        .with(user(player)).with(csrf())
                        .param("action", "pickup"))
                .andReturn()
                .getResponse()
                .getStatus();
    }

    private String exploreAndReadStatus(
            final UUID sessionId, final String player, final String routeId, final String discoveryId)
            throws Exception {
        final MvcResult result = mockMvc.perform(
                        post("/game-sessions/" + sessionId + "/routes/" + routeId + "/discoveries/" + discoveryId)
                                .with(user(player)).with(csrf()))
                .andExpect(status().isOk())
                .andReturn();
        return JsonPath.read(result.getResponse().getContentAsString(), "$.status");
    }

    private <T> List<T> runConcurrently(final Callable<T> first, final Callable<T> second) throws Exception {
        final CyclicBarrier barrier = new CyclicBarrier(2);
        try (ExecutorService executor = Executors.newFixedThreadPool(2)) {
            final Future<T> firstFuture = executor.submit(() -> {
                barrier.await(5, TimeUnit.SECONDS);
                return first.call();
            });
            final Future<T> secondFuture = executor.submit(() -> {
                barrier.await(5, TimeUnit.SECONDS);
                return second.call();
            });
            return List.of(
                    firstFuture.get(10, TimeUnit.SECONDS),
                    secondFuture.get(10, TimeUnit.SECONDS));
        }
    }
}
