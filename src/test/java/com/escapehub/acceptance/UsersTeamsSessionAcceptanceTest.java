package com.escapehub.acceptance;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;

import com.escapehub.gameplay.application.CreateGameSessionService;
import com.escapehub.gameplay.application.JoinGameSessionService;
import com.escapehub.gameplay.application.SharedStateService;
import com.escapehub.gameplay.domain.GameSession;
import com.escapehub.gameplay.domain.SessionParticipants;
import com.escapehub.gameplay.infrastructure.InMemorySessionParticipantsRepository;
import com.escapehub.team.application.JoinTeamService;
import com.escapehub.team.application.TeamService;
import com.escapehub.team.domain.Team;
import com.escapehub.team.domain.TeamRepository;
import com.escapehub.user.application.RegistrationService;
import com.escapehub.user.domain.User;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.authentication.dao.DaoAuthenticationProvider;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

/**
 * US-054: complete user, team and game-session acceptance flow.
 */
@SpringBootTest
class UsersTeamsSessionAcceptanceTest {

    @Autowired
    private RegistrationService registrationService;

    @Autowired
    private UserDetailsService userDetailsService;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private TeamService teamService;

    @Autowired
    private JoinTeamService joinTeamService;

    @Autowired
    private CreateGameSessionService createGameSessionService;

    @Autowired
    private JoinGameSessionService joinGameSessionService;

    @Autowired
    private SharedStateService sharedStateService;

    @Autowired
    private InMemorySessionParticipantsRepository sessionParticipantsRepository;

    @MockitoBean
    private TeamRepository teamRepository;

    private final AtomicReference<Team> storedTeam = new AtomicReference<>();

    @BeforeEach
    void setUpTeamRepository() {
        when(teamRepository.existsByJoinCode(anyString())).thenReturn(false);
        when(teamRepository.save(any(Team.class))).thenAnswer(invocation -> {
            final Team team = invocation.getArgument(0);
            team.setId(team.getId() == null ? 1L : team.getId());
            storedTeam.set(team);
            return team;
        });
        when(teamRepository.findByJoinCode(anyString())).thenAnswer(invocation ->
                storedTeam.get() != null
                        && storedTeam.get().getJoinCode().equals(invocation.getArgument(0))
                        ? Optional.of(storedTeam.get())
                        : Optional.empty());
    }

    @Test
    void registeredUsersCreateAndJoinTeamThenCreateAndJoinGameSession() {
        final User creator = registrationService.register(
                "us054_creator", "us054_creator@example.com", "secret123");
        final User participant = registrationService.register(
                "us054_participant", "us054_participant@example.com", "secret123");
        final User outsider = registrationService.register(
                "us054_outsider", "us054_outsider@example.com", "secret123");

        assertAuthenticated(creator.username(), "secret123");
        assertAuthenticated(participant.username(), "secret123");
        assertAuthenticated(outsider.username(), "secret123");

        final Team team = teamService.createTeam(creator.id(), "Acceptance team");
        assertTrue(team.isMember(creator.id()));
        assertTrue(team.isCreator(creator.id()));

        assertEquals("Έγινες μέλος της ομάδας.",
                joinTeamService.joinTeam(participant.id(), "  " + team.getJoinCode().toLowerCase() + "  "));
        assertTrue(team.isMember(participant.id()));
        assertFalse(team.isCreator(participant.id()));
        assertFalse(team.isMember(outsider.id()));
        assertFalse(team.isCreator(outsider.id()));

        final GameSession session = createGameSessionService.createSession(creator.username());
        final SessionParticipants participants = joinGameSessionService.joinSession(
                session.joinCode(), participant.username());

        assertTrue(participants.getPlayers().contains(creator.username()));
        assertTrue(participants.getPlayers().contains(participant.username()));
        assertEquals(creator.username(), session.creatorUsername());
        assertFalse(participants.getPlayers().contains(outsider.username()));

        sharedStateService.snapshot(session.id(), creator.username());
        sharedStateService.snapshot(session.id(), participant.username());
        assertThrows(
                AccessDeniedException.class,
                () -> sharedStateService.snapshot(session.id(), outsider.username()));

        final SessionParticipants outsiderAttempt = sessionParticipantsRepository
                .findBySessionId(session.id())
                .orElseThrow();
        assertFalse(outsiderAttempt.getPlayers().contains(outsider.username()));
    }

    private void assertAuthenticated(final String username, final String password) {
        final DaoAuthenticationProvider provider =
                new DaoAuthenticationProvider(userDetailsService);
        provider.setPasswordEncoder(passwordEncoder);

        final Authentication authentication = provider.authenticate(
                UsernamePasswordAuthenticationToken.unauthenticated(username, password));

        assertTrue(authentication.isAuthenticated());
        assertEquals(username, authentication.getName());
    }
}
