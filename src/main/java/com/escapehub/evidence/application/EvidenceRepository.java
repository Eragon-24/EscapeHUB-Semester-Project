package com.escapehub.evidence.application;

import com.escapehub.evidence.domain.EvidenceEntry;
import java.util.List;
import java.util.UUID;

public interface EvidenceRepository {
    EvidenceEntry save(EvidenceEntry entry);

    /** Returns the full session journal, including entries owned by earlier mission runs. */
    List<EvidenceEntry> findBySessionId(UUID sessionId);

    /** Returns evidence owned by exactly one mission run; use this for run save/resume snapshots. */
    List<EvidenceEntry> findByMissionRunId(UUID missionRunId);
}
