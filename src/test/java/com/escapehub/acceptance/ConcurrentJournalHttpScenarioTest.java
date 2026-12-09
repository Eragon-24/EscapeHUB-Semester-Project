package com.escapehub.acceptance;

import static org.junit.jupiter.api.Assertions.assertEquals;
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
import com.jayway.jsonpath.JsonPath;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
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
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

/**
 * Scenario 5 through the real HTTP stack: two players of one team add clues to the shared journal at the same time.
 * The conflict policy is the one of {@link ConcurrentJournalScenarioTest}: different clues are both kept, the same
 * clue is stored once and the second request gets {@code 409}.
 */
@SpringBootTest
class ConcurrentJournalHttpScenarioTest {

    @Autowired
    private WebApplicationContext context;

    @Autowired
    private CreateGameSessionService createService;

    @Autowired
    private JoinGameSessionService joinService;

    @MockitoBean(name = "puzzleFactProvider")
    private PuzzleFactProvider facts;

    private MockMvc mockMvc;
    private GameSession team;

    @BeforeEach
    void setUp() throws Exception {
        mockMvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
        org.mockito.Mockito.when(facts.sourceName()).thenReturn("Journal scenario provider");
        team = createService.createSession("jr_alice");
        joinService.joinSession(team.joinCode(), "jr_bob");
        mockMvc.perform(post("/game-sessions/" + team.joinCode() + "/game")
                        .with(user("jr_alice")).with(csrf()))
                .andExpect(status().isOk());
    }

    private int addClue(final String player, final String evidenceId) throws Exception {
        return mockMvc.perform(post("/game-sessions/" + team.joinCode() + "/journal")
                        .with(user(player)).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"evidenceId\":\"" + evidenceId + "\"}"))
                .andReturn().getResponse().getStatus();
    }

    private List<Integer> race(final Callable<Integer> first, final Callable<Integer> second) throws Exception {
        final CyclicBarrier barrier = new CyclicBarrier(2);
        try (ExecutorService pool = Executors.newFixedThreadPool(2)) {
            final List<Future<Integer>> futures = new ArrayList<>();
            for (final Callable<Integer> call : List.of(first, second)) {
                futures.add(pool.submit(() -> {
                    barrier.await(5, TimeUnit.SECONDS);
                    return call.call();
                }));
            }
            return List.of(futures.get(0).get(10, TimeUnit.SECONDS), futures.get(1).get(10, TimeUnit.SECONDS));
        }
    }

    @Test
    void twoPlayersAddingDifferentCluesBothSucceedAndBothSeeBoth() throws Exception {
        final List<Integer> statuses = race(
                () -> addClue("jr_alice", "LAB_NOTEBOOK"),
                () -> addClue("jr_bob", "CHEMICAL_FORMULA"));

        assertEquals(List.of(201, 201), statuses);
        for (final String player : List.of("jr_alice", "jr_bob")) {
            final String body = mockMvc.perform(get("/game-sessions/" + team.joinCode() + "/journal")
                            .with(user(player)))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.length()").value(2))
                    .andReturn().getResponse().getContentAsString();
            final List<String> clues = JsonPath.read(body, "$[*].evidenceId");
            final List<String> runs = JsonPath.read(body, "$[*].missionRunId");
            final List<String> sessions = JsonPath.read(body, "$[*].sessionId");
            assertEquals(Set.of("LAB_NOTEBOOK", "CHEMICAL_FORMULA"), Set.copyOf(clues));
            assertEquals(1, Set.copyOf(runs).size(), "both clues belong to the same mission run");
            assertEquals(Set.of(team.id().toString()), Set.copyOf(sessions));
        }
    }

    @Test
    void twoPlayersAddingTheSameClueGetOneCreatedAndOneConflict() throws Exception {
        final List<Integer> statuses = race(
                () -> addClue("jr_alice", "EXIT_SCHEMATIC"),
                () -> addClue("jr_bob", "EXIT_SCHEMATIC"));

        assertEquals(1, statuses.stream().filter(code -> code == 201).count());
        assertEquals(1, statuses.stream().filter(code -> code == 409).count());
        mockMvc.perform(get("/game-sessions/" + team.joinCode() + "/journal").with(user("jr_alice")))
                .andExpect(jsonPath("$.length()").value(1));
    }
}
