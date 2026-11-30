package com.escapehub.gameplay.application;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.escapehub.gameplay.domain.Game;
import com.escapehub.gameplay.domain.GameSession;
import com.escapehub.gameplay.domain.InventoryItem;
import com.escapehub.gameplay.domain.InventoryItemKind;
import com.escapehub.gameplay.domain.InventoryView;
import com.escapehub.gameplay.domain.ItemType;
import com.escapehub.gameplay.infrastructure.InMemoryGameRepository;
import com.escapehub.gameplay.infrastructure.InMemoryGameSessionRepository;
import com.escapehub.gameplay.infrastructure.InMemorySessionParticipantsRepository;
import com.escapehub.gameplay.infrastructure.InMemorySessionUpdateChannel;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.AccessDeniedException;

class InventoryServiceTest {

    private final Clock clock = Clock.fixed(Instant.parse("2026-11-30T10:00:00Z"), ZoneOffset.UTC);

    private InMemoryGameSessionRepository sessions;
    private InMemoryGameRepository games;
    private GameStateService gameStates;
    private SharedStateService sharedState;
    private InventoryService inventory;
    private GameSession session;

    @BeforeEach
    void setUp() {
        sessions = new InMemoryGameSessionRepository();
        final InMemorySessionParticipantsRepository participants =
                new InMemorySessionParticipantsRepository();
        games = new InMemoryGameRepository();
        gameStates = new GameStateService(
                sessions, participants, games, new InMemorySessionUpdateChannel(), clock);
        final RoomItemCatalog catalog = new RoomItemCatalog(Map.of(
                "abandoned-laboratory", Map.of(
                        "lab-notebook", "Σημειωματάριο",
                        "silver-key", "Ασημένιο κλειδί")));
        sharedState = new SharedStateService(sessions, participants, gameStates, List.of(), catalog);
        inventory = new InventoryService(sharedState, catalog);
        session = new CreateGameSessionService(sessions).createSession("alice");
        new JoinGameSessionService(sessions, participants).joinSession(session.joinCode(), "bob");
    }

    @Test
    void newSessionHasAnEmptyInventory() {
        final InventoryView view = inventory.getInventory(session.id(), "alice");

        assertEquals(session.id(), view.sessionId());
        assertEquals(0, view.count());
        assertTrue(view.items().isEmpty());
    }

    @Test
    void collectedItemAppearsWithItsDisplayName() {
        sharedState.interact(session.id(), "alice", "lab-notebook", "pickup");

        final InventoryView view = inventory.getInventory(session.id(), "alice");

        assertEquals(1, view.count());
        assertEquals(
                new InventoryItem("lab-notebook", "Σημειωματάριο", InventoryItemKind.ROOM_ITEM),
                view.items().get(0));
    }

    @Test
    void allParticipantsOfTheSessionSeeTheSameInventory() {
        sharedState.interact(session.id(), "alice", "lab-notebook", "pickup");
        sharedState.interact(session.id(), "bob", "silver-key", "collect");

        final InventoryView forAlice = inventory.getInventory(session.id(), "alice");
        final InventoryView forBob = inventory.getInventory(session.id(), "bob");

        assertEquals(2, forAlice.count());
        assertEquals(forAlice, forBob);
    }

    @Test
    void duplicateCollectionIsRejectedAndItemIsListedOnce() {
        sharedState.interact(session.id(), "alice", "lab-notebook", "pickup");

        assertThrows(StateChangeRejectedException.class,
                () -> sharedState.interact(session.id(), "bob", "lab-notebook", "pickup"));

        assertEquals(1, inventory.getInventory(session.id(), "bob").count());
    }

    @Test
    void inventoriesOfDifferentSessionsAreSeparate() {
        final GameSession other = new CreateGameSessionService(sessions).createSession("carol");
        sharedState.interact(session.id(), "alice", "lab-notebook", "pickup");

        assertEquals(1, inventory.getInventory(session.id(), "alice").count());
        assertEquals(0, inventory.getInventory(other.id(), "carol").count());

        sharedState.interact(other.id(), "carol", "silver-key", "pickup");
        assertEquals("lab-notebook", inventory.getInventory(session.id(), "alice").items().get(0).id());
        assertEquals("silver-key", inventory.getInventory(other.id(), "carol").items().get(0).id());
    }

    @Test
    void aNewRunOfTheSamePlayersStartsWithItsOwnEmptyInventory() {
        sharedState.interact(session.id(), "alice", "lab-notebook", "pickup");

        final GameSession nextRun = new CreateGameSessionService(sessions).createSession("alice");

        assertEquals(0, inventory.getInventory(nextRun.id(), "alice").count());
        sharedState.interact(nextRun.id(), "alice", "lab-notebook", "pickup");
        assertEquals(1, inventory.getInventory(nextRun.id(), "alice").count());
        assertEquals(1, inventory.getInventory(session.id(), "alice").count());
    }

    @Test
    void keyItemsOfTheGameProgressAreListedToo() {
        final Game game = new Game(session.id());
        game.collectItem(ItemType.LAB_KEY);
        games.save(game);
        sharedState.interact(session.id(), "alice", "lab-notebook", "pickup");

        final List<InventoryItem> items = inventory.getInventory(session.id(), "alice").items();

        assertEquals(2, items.size());
        assertEquals(InventoryItemKind.ROOM_ITEM, items.get(0).kind());
        assertEquals(
                new InventoryItem("lab-key", "Κλειδί εργαστηρίου", InventoryItemKind.KEY_ITEM),
                items.get(1));
    }

    @Test
    void collectedItemStaysVisibleAfterTheTeamLeavesTheRoom() {
        sharedState.interact(session.id(), "alice", "lab-notebook", "pickup");
        gameStates.changeRoom(session.joinCode(), "alice", "vault");

        assertEquals(1, inventory.getInventory(session.id(), "bob").count());
    }

    @Test
    void clientCannotForgeAnInventoryItemThroughTheStateApi() {
        assertThrows(StateChangeRejectedException.class,
                () -> sharedState.applyChange(session.id(), "alice", "inventory.silver-key", "true"));

        assertEquals(0, inventory.getInventory(session.id(), "alice").count());
    }

    @Test
    void nonParticipantsAndUnknownSessionsAreRefused() {
        assertThrows(AccessDeniedException.class, () -> inventory.getInventory(session.id(), "mallory"));
        assertThrows(NoSuchElementException.class, () -> inventory.getInventory(UUID.randomUUID(), "alice"));
    }
}