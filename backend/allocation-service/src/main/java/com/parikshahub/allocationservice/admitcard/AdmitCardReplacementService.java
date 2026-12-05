package com.parikshahub.allocationservice.admitcard;

import com.parikshahub.common.events.EventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Map;

@Service
public class AdmitCardReplacementService {

    // Higher than the default priority (0) used for bulk SEAT_ALLOCATED
    // events - EventPoller's claim query orders by "priority DESC", so an
    // urgent replacement is picked up ahead of whatever bulk backlog is
    // already queued, with no change needed to EventPoller itself.
    private static final int URGENT_PRIORITY = 100;

    private final AdmitCardRepository admitCardRepository;
    private final EventPublisher eventPublisher;

    public AdmitCardReplacementService(AdmitCardRepository admitCardRepository, EventPublisher eventPublisher) {
        this.admitCardRepository = admitCardRepository;
        this.eventPublisher = eventPublisher;
    }

    @Transactional
    public AdmitCard requestReplacement(long candidateId) {
        AdmitCard current = admitCardRepository.findActiveByCandidateId(candidateId)
                .orElseThrow(() -> new IllegalStateException("No active admit card for candidate " + candidateId));

        // Flips the old card to INVALID right now, in this transaction - this
        // is what makes it "immediately show as INVALID everywhere", not
        // whenever the new PDF eventually finishes generating.
        int rows = admitCardRepository.invalidateActive(candidateId);
        if (rows == 0) {
            // Lost a race with a concurrent replacement request for the same
            // candidate - whoever won it already queued the regeneration.
            throw new IllegalStateException("Admit card for candidate " + candidateId + " was already replaced");
        }

        int nextVersion = current.getVersion() + 1;

        // Published in the same transaction as the invalidate (outbox
        // pattern): if this transaction rolls back, we never end up with an
        // invalidated card and no regeneration queued behind it.
        eventPublisher.publish("allocation-service", "ADMIT_CARD_REPLACEMENT_REQUESTED", Map.of(
                "candidateId", candidateId,
                "seatId", current.getSeatId(),
                "version", nextVersion
        ), URGENT_PRIORITY);

        return current;
    }
}
