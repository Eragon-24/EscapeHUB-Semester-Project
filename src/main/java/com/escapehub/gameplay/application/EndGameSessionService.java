package com.escapehub.gameplay.application;

import com.escapehub.gameplay.domain.GameSession;
import com.escapehub.gameplay.domain.SessionParticipants;
import java.util.Locale;
import org.springframework.stereotype.Service;

/**
 * Terminates an active game session so no further actions or joins can occur.
 */
@Service
public class EndGameSessionService {

    private final GameSessionRepository gameSessionRepository;
    private final SessionParticipantsRepository participantsRepository;

    /**
     * Creates the end-session use case service.
     *
     * @param gameSessionRepository  repository for game sessions
     * @param participantsRepository repository for session participants
     */
    public EndGameSessionService(
            final GameSessionRepository gameSessionRepository,
            final SessionParticipantsRepository participantsRepository) {
        this.gameSessionRepository = gameSessionRepository;
        this.participantsRepository = participantsRepository;
    }

    /**
     * Deactivates an active game session when requested by its creator.
     *
     * @param joinCode session join code
     * @param username authenticated requester's username
     */
    public synchronized void endSession(final String joinCode, final String username) {
        if (joinCode == null || joinCode.isBlank()) {
            throw new IllegalArgumentException("Ο κωδικός συνεδρίας δεν μπορεί να είναι κενός.");
        }
        if (username == null || username.isBlank()) {
            throw new IllegalArgumentException("Απαιτείται σύνδεση χρήστη.");
        }

        final String normalizedCode = joinCode.trim().toUpperCase(Locale.ROOT);
        final GameSession session = gameSessionRepository.findByJoinCode(normalizedCode)
                .orElseThrow(() -> new GameSessionNotFoundException("Μη έγκυρος κωδικός συνεδρίας."));

        final SessionParticipants participants = participantsRepository
                .findBySessionId(session.id())
                .orElseGet(() -> new SessionParticipants(session.id(), session.creatorUsername()));

        if (!participants.isActive()) {
            throw new IllegalStateException("Η συνεδρία έχει ήδη τερματιστεί.");
        }

        final String cleanUsername = username.trim();
        final boolean isParticipant = participants.getPlayers().stream()
                .anyMatch(player -> player.equalsIgnoreCase(cleanUsername));
        if (!isParticipant) {
            throw new SecurityException("Δεν συμμετέχετε σε αυτή τη συνεδρία.");
        }
        if (!session.creatorUsername().equalsIgnoreCase(cleanUsername)) {
            throw new SecurityException("Μόνο ο Host μπορεί να τερματίσει τη συνεδρία.");
        }

        participants.deactivate();
        participantsRepository.save(participants);
    }
}
