package com.escapehub.gameplay.application;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.escapehub.gameplay.domain.GameSession;
import com.escapehub.gameplay.domain.GameState;
import com.escapehub.gameplay.domain.ItemInteractionResult;
import com.escapehub.gameplay.domain.ItemType;
import com.escapehub.gameplay.domain.SessionParticipants;
import com.escapehub.gameplay.infrastructure.InMemoryGameRepository;
import com.escapehub.gameplay.infrastructure.InMemoryGameSessionRepository;
import com.escapehub.gameplay.infrastructure.InMemoryMissionRunRepository;
import com.escapehub.gameplay.infrastructure.InMemorySessionParticipantsRepository;
import com.escapehub.gameplay.infrastructure.InMemorySessionUpdateChannel;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.AccessDeniedException;

class UseItemInInteractionServiceTest {

    private InMemoryGameSessionRepository sessionRepository;
    private InMemorySessionParticipantsRepository participantsRepository;
    private InMemoryGameRepository gameRepository;
    private GameStateService gameStateService;
    private UseItemInInteractionService useItemService;

    @BeforeEach
    void setUp() {
        final Clock fixedClock = Clock.fixed(Instant.parse("2026-11-29T18:00:00Z"), ZoneOffset.UTC);
        sessionRepository = new InMemoryGameSessionRepository();
        participantsRepository = new InMemorySessionParticipantsRepository();
        gameRepository = new InMemoryGameRepository();
        final InMemorySessionUpdateChannel updateChannel = new InMemorySessionUpdateChannel();
        gameStateService = new GameStateService(
                sessionRepository,
                participantsRepository,
                gameRepository,
                new InMemoryMissionRunRepository(),
                updateChannel,
                fixedClock);
        final SharedStateService sharedStateService = new SharedStateService(
                sessionRepository,
                participantsRepository,
                gameStateService,
                List.of(),
                new RoomItemCatalog());
        useItemService = new UseItemInInteractionService(
                sessionRepository, sharedStateService, gameStateService);
    }

    @Test
    void acceptsCompatibleItemFromInventoryConsumesItAndUpdatesGameState() {
        final GameSession session = createActiveSession("ABCDEF", "alice");
        gameStateService.enterGame(session.joinCode(), "alice");
        gameStateService.completePuzzle(
                session.joinCode(), "alice", "storage-puzzle", Set.of(ItemType.STORAGE_KEY));

        final ItemInteractionResult result = useItemService.useItem(
                session.id(), "alice", "storage-cabinet", ItemType.STORAGE_KEY);

        assertTrue(result.accepted());
        assertEquals("ACCEPTED", result.status());

        final GameState updated = gameStateService.getState(session.joinCode(), "alice").orElseThrow();
        assertEquals("COMPLETED", updated.attributes().get("interactions.storage-cabinet"));
        assertEquals("true", updated.attributes().get("unlocked.puzzles.storage-lock"));
        assertFalse(updated.collectedItems().contains(ItemType.STORAGE_KEY));
    }

    @Test
    void rejectsItemNotPresentInSessionInventoryWithoutChangingState() {
        final GameSession session = createActiveSession("GHJKLM", "alice");
        final GameState initial = gameStateService.enterGame(session.joinCode(), "alice");

        final ItemInteractionResult result = useItemService.useItem(
                session.id(), "alice", "storage-cabinet", ItemType.STORAGE_KEY);

        assertFalse(result.accepted());
        assertEquals("ITEM_NOT_IN_INVENTORY", result.status());

        final GameState after = gameStateService.getState(session.joinCode(), "alice").orElseThrow();
        assertEquals(initial.version(), after.version());
        assertFalse(after.attributes().containsKey("interactions.storage-cabinet"));
    }

    @Test
    void rejectsWrongItemEvenWhenOwnedInInventoryWithoutChangingState() {
        final GameSession session = createActiveSession("NPQRST", "alice");
        gameStateService.enterGame(session.joinCode(), "alice");
        gameStateService.completePuzzle(
                session.joinCode(), "alice", "office-puzzle", Set.of(ItemType.OFFICE_KEY));
        final GameState before = gameStateService.getState(session.joinCode(), "alice").orElseThrow();

        final ItemInteractionResult result = useItemService.useItem(
                session.id(), "alice", "storage-cabinet", ItemType.OFFICE_KEY);

        assertFalse(result.accepted());
        assertEquals("INCOMPATIBLE_ITEM", result.status());

        final GameState after = gameStateService.getState(session.joinCode(), "alice").orElseThrow();
        assertEquals(before.version(), after.version());
        assertTrue(after.collectedItems().contains(ItemType.OFFICE_KEY));
        assertFalse(after.attributes().containsKey("interactions.storage-cabinet"));
    }

    @Test
    void isolatesInventoryAcrossDifferentSessions() {
        final GameSession sessionA = createActiveSession("UVWXYZ", "alice");
        final GameSession sessionB = createActiveSession("BCDFGH", "bob");
        gameStateService.enterGame(sessionA.joinCode(), "alice");
        gameStateService.enterGame(sessionB.joinCode(), "bob");
        gameStateService.completePuzzle(
                sessionA.joinCode(), "alice", "storage-puzzle", Set.of(ItemType.STORAGE_KEY));

        final ItemInteractionResult resultInSessionB = useItemService.useItem(
                sessionB.id(), "bob", "storage-cabinet", ItemType.STORAGE_KEY);

        assertFalse(resultInSessionB.accepted());
        assertEquals("ITEM_NOT_IN_INVENTORY", resultInSessionB.status());
    }

    @Test
    void rejectsUnknownInteractionAndNonParticipants() {
        final GameSession session = createActiveSession("KLMNPQ", "alice");
        gameStateService.enterGame(session.joinCode(), "alice");

        assertThrows(
                NoSuchElementException.class,
                () -> useItemService.useItem(
                        session.id(), "alice", "unknown-door", ItemType.LAB_KEY));

        assertThrows(
                AccessDeniedException.class,
                () -> useItemService.useItem(
                        session.id(), "intruder", "storage-cabinet", ItemType.STORAGE_KEY));
    }

    private GameSession createActiveSession(final String joinCode, final String creator) {
        final UUID sessionId = UUID.randomUUID();
        final GameSession session = new GameSession(
                sessionId, joinCode, creator, Instant.parse("2026-11-29T18:00:00Z"));
        sessionRepository.save(session);
        final SessionParticipants participants = new SessionParticipants(sessionId, creator);
        participantsRepository.save(participants);
        return session;
    }
}