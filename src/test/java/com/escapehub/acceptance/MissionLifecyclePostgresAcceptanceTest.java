package com.escapehub.acceptance;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.escapehub.EscapeHubApplication;
import com.escapehub.evidence.application.AddEvidenceCommand;
import com.escapehub.evidence.application.JournalService;
import com.escapehub.gameplay.application.BranchRouteService;
import com.escapehub.gameplay.application.CreateGameSessionService;
import com.escapehub.gameplay.application.DiscoveryResult;
import com.escapehub.gameplay.application.InventoryService;
import com.escapehub.gameplay.application.JoinGameSessionService;
import com.escapehub.gameplay.application.MissionRunService;
import com.escapehub.gameplay.application.PuzzleSubmissionResult;
import com.escapehub.gameplay.application.SharedStateService;
import com.escapehub.gameplay.application.SubmitPuzzleAnswerService;
import com.escapehub.gameplay.domain.GameSession;
import com.escapehub.gameplay.domain.MissionRun;
import com.escapehub.gameplay.domain.MissionRunStatus;
import com.escapehub.gameplay.domain.MissionSnapshot;
import com.escapehub.gameplay.domain.RouteMap;
import java.util.Locale;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * US-055: a selected mission run and its gameplay state survive a complete application-context restart on PostgreSQL.
 */
@EnabledIfEnvironmentVariable(named = "DB_URL", matches = "jdbc:postgresql:.+")
class MissionLifecyclePostgresAcceptanceTest {

    private static final String SELECTED_MISSION = "laboratory";
    private static final String NEXT_MISSION = "sealed-archive";

    @Test
    void missionProgressSurvivesApplicationRestartAndIsIsolatedFromTheNextRun() {
        Fixture fixture;
        try (ConfigurableApplicationContext application = startApplication()) {
            final JdbcTemplate jdbc = application.getBean(JdbcTemplate.class);
            assertTrue(jdbc.queryForObject("SELECT version()", String.class)
                    .toLowerCase(Locale.ROOT).contains("postgresql"));

            fixture = createFixture(application, jdbc);
            try {
                playSelectedMission(application, fixture);
            } catch (final RuntimeException | AssertionError failure) {
                removeFixture(jdbc, fixture);
                throw failure;
            }
        }

        try (ConfigurableApplicationContext restartedApplication = startApplication()) {
            final JdbcTemplate jdbc = restartedApplication.getBean(JdbcTemplate.class);
            try {
                verifyResumeAndRunIsolation(restartedApplication, fixture);
            } finally {
                removeFixture(jdbc, fixture);
            }
        }
    }

    private static ConfigurableApplicationContext startApplication() {
        return new SpringApplicationBuilder(EscapeHubApplication.class)
                .profiles("postgres")
                .web(WebApplicationType.SERVLET)
                .run("--spring.main.banner-mode=off", "--server.port=0");
    }

    private static Fixture createFixture(
            final ConfigurableApplicationContext application,
            final JdbcTemplate jdbc) {
        final String suffix = UUID.randomUUID().toString().replace("-", "").substring(0, 12);
        final String creator = "run_owner_" + suffix;
        final String player = "run_player_" + suffix;
        jdbc.update("INSERT INTO user_account (username, email, password_hash) VALUES (?, ?, 'x')",
                creator, creator + "@example.com");
        jdbc.update("INSERT INTO user_account (username, email, password_hash) VALUES (?, ?, 'x')",
                player, player + "@example.com");

        final GameSession session = application.getBean(CreateGameSessionService.class).createSession(creator);
        application.getBean(JoinGameSessionService.class).joinSession(session.joinCode(), player);
        application.getBean(SharedStateService.class).snapshot(session.id(), player);
        final MissionRun selectedRun = application.getBean(MissionRunService.class)
                .startNewRun(session.id(), creator, SELECTED_MISSION);
        return new Fixture(session.id(), session.joinCode(), creator, player, selectedRun.id());
    }

    private static void playSelectedMission(
            final ConfigurableApplicationContext application,
            final Fixture fixture) {
        final SharedStateService sharedState = application.getBean(SharedStateService.class);
        final SubmitPuzzleAnswerService answers = application.getBean(SubmitPuzzleAnswerService.class);
        final BranchRouteService routes = application.getBean(BranchRouteService.class);
        final JournalService journal = application.getBean(JournalService.class);

        sharedState.snapshot(fixture.sessionId(), fixture.player());
        sharedState.interact(fixture.sessionId(), fixture.player(), "lab-notebook", "pickup");
        assertEquals(PuzzleSubmissionResult.Status.ACCEPTED, answers.submit(
                fixture.sessionId(), fixture.player(), "chest", "483920").status());
        assertEquals(DiscoveryResult.Status.DISCOVERED, routes.explore(
                fixture.sessionId(), fixture.player(), "archive", "archive-logbook").status());
        journal.addEvidence(fixture.joinCode(), fixture.player(),
                new AddEvidenceCommand("LAB_NOTEBOOK", null, null, null));
    }

    private static void verifyResumeAndRunIsolation(
            final ConfigurableApplicationContext application,
            final Fixture fixture) {
        final MissionRunService runs = application.getBean(MissionRunService.class);
        final SharedStateService sharedState = application.getBean(SharedStateService.class);
        final BranchRouteService routes = application.getBean(BranchRouteService.class);
        final JournalService journal = application.getBean(JournalService.class);
        final InventoryService inventory = application.getBean(InventoryService.class);

        final MissionSnapshot resumed = runs.resumeRun(fixture.sessionId(), fixture.player());
        assertEquals(fixture.runId(), resumed.missionRun().id());
        assertEquals(SELECTED_MISSION, resumed.missionRun().missionId());
        assertEquals(MissionRunStatus.ACTIVE, resumed.missionRun().status());
        assertTrue(resumed.gameState().completedPuzzleIds().contains("chest"));
        assertEquals("true", resumed.gameState().attributes()
                .get(RouteMap.DISCOVERY_KEY_PREFIX + "archive-logbook"));
        assertTrue(resumed.evidence().stream().anyMatch(entry -> entry.evidenceId().equals("LAB_NOTEBOOK")));
        assertEquals(BranchRouteService.DiscoveryState.DISCOVERED,
                routes.view(fixture.sessionId(), fixture.player()).routes().stream()
                        .flatMap(route -> route.discoveries().stream())
                        .filter(discovery -> discovery.id().equals("archive-logbook"))
                        .findFirst().orElseThrow().state());
        assertTrue(inventory.getInventory(fixture.sessionId(), fixture.runId(), fixture.player()).items().stream()
                .anyMatch(item -> item.id().equals("lab-notebook")));

        final MissionRun nextRun = runs.startNewRun(fixture.sessionId(), fixture.creator(), NEXT_MISSION);
        final var freshState = sharedState.snapshot(fixture.sessionId(), fixture.player());
        assertNotEquals(fixture.runId(), nextRun.id());
        assertEquals(nextRun.id(), freshState.missionRunId());
        assertEquals("archive-lobby", freshState.currentRoomId());
        assertTrue(freshState.completedPuzzleIds().isEmpty());
        assertFalse(freshState.attributes().containsKey(RouteMap.DISCOVERY_KEY_PREFIX + "archive-logbook"));
        assertEquals(0, inventory.getInventory(fixture.sessionId(), fixture.player()).count());
        assertTrue(journal.viewJournal(fixture.joinCode(), fixture.player(), null).isEmpty());
        assertEquals(1, journal.viewJournal(
                fixture.sessionId(), fixture.runId(), fixture.player(), null).size());
    }

    private static void removeFixture(final JdbcTemplate jdbc, final Fixture fixture) {
        jdbc.update("DELETE FROM game_session WHERE id = ?", fixture.sessionId());
        jdbc.update("DELETE FROM user_account WHERE username IN (?, ?)", fixture.creator(), fixture.player());
    }

    private record Fixture(
            UUID sessionId,
            String joinCode,
            String creator,
            String player,
            UUID runId) {
    }
}