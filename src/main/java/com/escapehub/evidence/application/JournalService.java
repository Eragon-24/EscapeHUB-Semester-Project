package com.escapehub.evidence.application;

import com.escapehub.evidence.domain.EvidenceCatalog;
import com.escapehub.evidence.domain.EvidenceEntry;
import com.escapehub.gameplay.application.GameSessionRepository;
import com.escapehub.gameplay.application.MissionRunRepository;
import com.escapehub.gameplay.application.SessionParticipantsRepository;
import com.escapehub.gameplay.domain.GameSession;
import com.escapehub.gameplay.domain.MissionRun;
import com.escapehub.gameplay.domain.SessionParticipants;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;
import org.springframework.dao.DataAccessException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;

/**
 * Application service for viewing, searching, and adding clues to a session's shared journal.
 */
@Service
public class JournalService {

    private final GameSessionRepository gameSessionRepository;
    private final SessionParticipantsRepository participantsRepository;
    private final EvidenceRepository evidenceRepository;
    private final MissionRunRepository missionRuns;

    /**
     * Creates the journal service backed by session, participant, and evidence repositories.
     *
     * @param gameSessionRepository  repository for game sessions
     * @param participantsRepository repository for session participants
     * @param evidenceRepository     shared repository storing session evidence entries
     */
    public JournalService(
            final GameSessionRepository gameSessionRepository,
            final SessionParticipantsRepository participantsRepository,
            final EvidenceRepository evidenceRepository,
            final MissionRunRepository missionRuns) {
        this.gameSessionRepository = gameSessionRepository;
        this.participantsRepository = participantsRepository;
        this.evidenceRepository = evidenceRepository;
        this.missionRuns = missionRuns;
    }

    /**
     * Returns all shared evidence entries for the session matching an optional search query.
     *
     * @param joinCode session join code
     * @param username authenticated user's username
     * @param query    optional filter text
     * @return matching shared evidence entries
     */
    public List<EvidenceEntry> viewJournal(
            final String joinCode, final String username, final String query) {
        final GameSession session = findSession(joinCode);
        requireActiveParticipantOrCreator(session, username);
        return evidenceRepository.findByMissionRunId(activeRun(session).id()).stream()
                .filter(entry -> entry.matches(query))
                .toList();
    }

    /** Reads one run's journal after validating that it belongs to the authorized team. */
    public List<EvidenceEntry> viewJournal(
            final UUID sessionId, final UUID missionRunId, final String username, final String query) {
        final GameSession session = findSession(sessionId);
        requireActiveParticipantOrCreator(session, username);
        final MissionRun run = requireOwnedRun(session, missionRunId);
        return evidenceRepository.findByMissionRunId(run.id()).stream()
                .filter(entry -> entry.matches(query))
                .toList();
    }

    /**
     * US-020: Validates eligibility and adds a unique discovered clue to the shared journal.
     *
     * @param joinCode session join code
     * @param username authenticated user's username
     * @param command  clue details to record
     * @return the newly recorded shared evidence entry
     */
    public EvidenceEntry addEvidence(
            final String joinCode,
            final String username,
            final AddEvidenceCommand command) {
        final GameSession session = findSession(joinCode);
        requireActiveParticipantOrCreator(session, username);
        final MissionRun run = activeRun(session);
        return addEvidence(session, run, username, command);
    }

    /** Adds evidence to a specific active run after validating its team and participant. */
    public EvidenceEntry addEvidence(
            final UUID sessionId,
            final UUID missionRunId,
            final String username,
            final AddEvidenceCommand command) {
        final GameSession session = findSession(sessionId);
        requireActiveParticipantOrCreator(session, username);
        final MissionRun run = requireOwnedRun(session, missionRunId);
        final boolean isActiveRun = missionRuns.findActiveBySessionId(session.id())
                .filter(active -> active.id().equals(run.id()))
                .isPresent();
        if (!isActiveRun) {
            throw new InactiveSessionException("Cannot modify a completed mission run.");
        }
        return addEvidence(session, run, username, command);
    }

    private EvidenceEntry addEvidence(
            final GameSession session, final MissionRun run, final String username,
            final AddEvidenceCommand command) {

        if (command == null || command.evidenceId() == null || command.evidenceId().isBlank()) {
            throw new InvalidEvidenceException("Το αναγνωριστικό στοιχείου είναι υποχρεωτικό.");
        }

        final EvidenceCatalog.ClueDefinition definition = EvidenceCatalog
                .findEligible(command.evidenceId())
                .orElseThrow(() -> new InvalidEvidenceException(
                        "Το στοιχείο δεν είναι επιλέξιμο για προσθήκη στο ημερολόγιο."));

        final boolean alreadyExists = evidenceRepository.findByMissionRunId(run.id()).stream()
                .anyMatch(existing -> definition.evidenceId().equals(existing.evidenceId()));
        if (alreadyExists) {
            throw new DuplicateEvidenceException(
                    "Το στοιχείο έχει ήδη προστεθεί στο κοινό ημερολόγιο της συνεδρίας.");
        }

        final String resolvedTitle = resolveText(command.title(), definition.defaultTitle());
        final String baseDescription = resolveText(
                command.description(), definition.defaultDescription());
        final String resolvedSource = resolveText(command.source(), definition.defaultSource());
        final String fullDescription = baseDescription + " (Πηγή: " + resolvedSource + ")";

        if (resolvedTitle.length() > 200) {
            throw new InvalidEvidenceException(
                    "Ο τίτλος του στοιχείου δεν μπορεί να υπερβαίνει τους 200 χαρακτήρες.");
        }
        if (fullDescription.length() > 2000) {
            throw new InvalidEvidenceException(
                    "Η περιγραφή του στοιχείου δεν μπορεί να υπερβαίνει τους 2000 χαρακτήρες.");
        }

        final EvidenceEntry entry = new EvidenceEntry(
                UUID.randomUUID(),
                session.id(),
                run.id(),
                definition.evidenceId(),
                resolvedTitle,
                fullDescription,
                Instant.now()
        );

        try {
            return evidenceRepository.save(entry);
        } catch (final DataIntegrityViolationException exception) {
            throw new DuplicateEvidenceException(
                    "Το στοιχείο έχει ήδη προστεθεί στο κοινό ημερολόγιο της συνεδρίας.",
                    exception);
        }
    }

    private GameSession findSession(final UUID sessionId) {
        return gameSessionRepository.findById(sessionId)
                .orElseThrow(() -> new SessionNotFoundException("Game session not found."));
    }

    private MissionRun requireOwnedRun(final GameSession session, final UUID missionRunId) {
        if (missionRunId == null) {
            throw new SessionNotFoundException("Mission run not found.");
        }
        return missionRuns.findById(missionRunId)
                .filter(run -> run.sessionId().equals(session.id()))
                .orElseThrow(() -> new SessionNotFoundException("Mission run not found."));
    }

    private MissionRun activeRun(final GameSession session) {
        return missionRuns.findActiveBySessionId(session.id()).orElseGet(() -> {
            try {
                return missionRuns.save(MissionRun.first(session.id(), session.id(), Instant.now()));
            } catch (final DataAccessException | IllegalArgumentException exception) {
                // Another player of the same team created the first run at the same moment: use that one.
                return missionRuns.findActiveBySessionId(session.id()).orElseThrow(() -> exception);
            }
        });
    }

    private GameSession findSession(final String joinCode) {
        if (joinCode == null || joinCode.isBlank()) {
            throw new SessionNotFoundException("Ο κωδικός συνεδρίας δεν μπορεί να είναι κενός.");
        }
        return gameSessionRepository.findByJoinCode(joinCode.trim().toUpperCase(Locale.ROOT))
                .orElseThrow(() -> new SessionNotFoundException("Μη έγκυρος κωδικός συνεδρίας."));
    }

    private void requireActiveParticipantOrCreator(
            final GameSession session, final String username) {
        if (username == null || username.isBlank()) {
            throw new InvalidEvidenceException("Απαιτείται σύνδεση χρήστη.");
        }
        final String name = username.trim();
        final boolean isCreator = session.creatorUsername().equalsIgnoreCase(name);
        final Optional<SessionParticipants> participantsOpt =
                participantsRepository.findBySessionId(session.id());

        if (participantsOpt.isPresent()) {
            final SessionParticipants participants = participantsOpt.get();
            final boolean isParticipant = participants.getPlayers().stream()
                    .anyMatch(player -> player.equalsIgnoreCase(name));
            if (!isCreator && !isParticipant) {
                throw new SecurityException("Δεν συμμετέχεις σε αυτή τη συνεδρία.");
            }
            if (!participants.isActive()) {
                throw new InactiveSessionException("Η συνεδρία δεν είναι πλέον ενεργή.");
            }
            return;
        }

        if (!isCreator) {
            throw new SecurityException("Δεν συμμετέχεις σε αυτή τη συνεδρία.");
        }
    }

    private String resolveText(final String candidate, final String fallback) {
        if (candidate == null || candidate.isBlank()) {
            return fallback;
        }
        return candidate.trim();
    }
}
