package com.parikshahub.applicationservice.objection;

import com.parikshahub.common.events.EventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Map;
import java.util.Optional;

@Service
public class ObjectionService {

    // Fixed objection refund, in paise, when an objection is upheld.
    private static final int REFUND_AMOUNT_PAISE = 10_000; // Rs 100

    private final ObjectionRepository objectionRepository;
    private final RefundRepository refundRepository;
    private final EventPublisher eventPublisher;

    public ObjectionService(ObjectionRepository objectionRepository,
                             RefundRepository refundRepository,
                             EventPublisher eventPublisher) {
        this.objectionRepository = objectionRepository;
        this.refundRepository = refundRepository;
        this.eventPublisher = eventPublisher;
    }

    public Objection submit(long candidateId, String questionId, String reason) {
        if (questionId == null || questionId.isBlank()) {
            throw new IllegalArgumentException("questionId is required");
        }
        if (reason == null || reason.isBlank()) {
            throw new IllegalArgumentException("reason is required");
        }
        return objectionRepository.insert(candidateId, questionId, reason);
    }

    @Transactional
    public ObjectionResolution resolve(long objectionId, boolean upheld, String idempotencyKey) {
        if (idempotencyKey == null || idempotencyKey.isBlank()) {
            throw new IllegalArgumentException("Idempotency-Key header is required");
        }

        Objection objection = objectionRepository.findById(objectionId);
        if (!"PENDING".equals(objection.getStatus())) {
            // Already resolved by an earlier call (or a race we lost below) -
            // return the existing outcome instead of resolving it again.
            return existingResolution(objection);
        }

        int rows = objectionRepository.markResolved(objectionId, upheld ? "UPHELD" : "REJECTED");
        if (rows == 0) {
            // Lost the compare-and-set race to a concurrent resolve call.
            Objection reloaded = objectionRepository.findById(objectionId);
            return existingResolution(reloaded);
        }
        objection.setStatus(upheld ? "UPHELD" : "REJECTED");

        if (!upheld) {
            return new ObjectionResolution(objection, null);
        }

        Optional<Long> insertedId = refundRepository.insertIfAbsent(
                objection.getCandidateId(), objectionId, idempotencyKey, REFUND_AMOUNT_PAISE, "SUCCESS");

        Refund refund;
        if (insertedId.isPresent()) {
            refund = new Refund();
            refund.setId(insertedId.get());
            refund.setCandidateId(objection.getCandidateId());
            refund.setObjectionId(objectionId);
            refund.setIdempotencyKey(idempotencyKey);
            refund.setAmountPaise(REFUND_AMOUNT_PAISE);
            refund.setStatus("SUCCESS");

            // Same transaction as the refund insert (outbox pattern): if this
            // transaction rolls back, no OBJECTION_REFUNDED event is left
            // behind for a refund that doesn't actually exist.
            eventPublisher.publish("application-service", "OBJECTION_REFUNDED", Map.of(
                    "refundId", refund.getId(),
                    "candidateId", objection.getCandidateId(),
                    "objectionId", objectionId,
                    "amountPaise", REFUND_AMOUNT_PAISE
            ));
        } else {
            // A refund for this objection already exists (e.g. the markResolved
            // race above was actually won by us, but a previous crashed attempt
            // had already inserted the refund before failing) - reuse it rather
            // than erroring out.
            refund = refundRepository.findByObjectionId(objectionId)
                    .orElseThrow(() -> new IllegalStateException("Refund insert conflicted but no row was found"));
        }

        return new ObjectionResolution(objection, refund);
    }

    private ObjectionResolution existingResolution(Objection objection) {
        Refund refund = "UPHELD".equals(objection.getStatus())
                ? refundRepository.findByObjectionId(objection.getId()).orElse(null)
                : null;
        return new ObjectionResolution(objection, refund);
    }
}
