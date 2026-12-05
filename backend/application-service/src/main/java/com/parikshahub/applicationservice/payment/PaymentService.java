package com.parikshahub.applicationservice.payment;

import com.parikshahub.applicationservice.candidate.Candidate;
import com.parikshahub.applicationservice.candidate.CandidateRepository;
import com.parikshahub.common.events.EventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.util.Map;
import java.util.Optional;

@Service
public class PaymentService {

    // Fixed exam fee, in paise. Kept as a server-side constant - never taken
    // from the request - so a client can never pay a different amount.
    private static final int EXAM_FEE_PAISE = 50_000; // Rs 500

    private final PaymentRepository paymentRepository;
    private final CandidateRepository candidateRepository;
    private final EventPublisher eventPublisher;
    private final Clock clock;

    public PaymentService(PaymentRepository paymentRepository,
                           CandidateRepository candidateRepository,
                           EventPublisher eventPublisher,
                           Clock clock) {
        this.paymentRepository = paymentRepository;
        this.candidateRepository = candidateRepository;
        this.eventPublisher = eventPublisher;
        this.clock = clock;
    }

    @Transactional
    public Payment recordPayment(long candidateId, String idempotencyKey) {
        if (idempotencyKey == null || idempotencyKey.isBlank()) {
            throw new IllegalArgumentException("Idempotency-Key header is required");
        }

        // Plain retry (same key, no concurrent request in flight): return the
        // existing payment without attempting another insert at all.
        Optional<Payment> existing = paymentRepository.findByIdempotencyKey(idempotencyKey);
        if (existing.isPresent()) {
            Payment payment = existing.get();
            payment.setNewlyCreated(false);
            return payment;
        }

        Optional<Long> insertedId = paymentRepository.insertIfAbsent(candidateId, idempotencyKey, EXAM_FEE_PAISE, "SUCCESS");
        if (insertedId.isEmpty()) {
            // Lost a race to a concurrent request using the same key - read
            // back whatever that request inserted instead of charging again.
            Payment payment = paymentRepository.findByIdempotencyKey(idempotencyKey)
                    .orElseThrow(() -> new IllegalStateException("Payment insert conflicted but no row was found"));
            payment.setNewlyCreated(false);
            return payment;
        }

        Payment payment = new Payment();
        payment.setId(insertedId.get());
        payment.setCandidateId(candidateId);
        payment.setIdempotencyKey(idempotencyKey);
        payment.setAmountPaise(EXAM_FEE_PAISE);
        payment.setStatus("SUCCESS");
        payment.setNewlyCreated(true);

        // allocation-service needs district preference and accessibility
        // needs to allocate a seat, but it must never query the app schema
        // directly (schemas are isolated per service) - so we look the
        // candidate up here and put everything it needs into the event
        // payload itself. clock.instant() (VirtualClock) rather than
        // Instant.now() so tests can control "confirmed at" deterministically.
        Candidate candidate = candidateRepository.findById(candidateId);
        Instant confirmedAt = clock.instant();

        // Published in the same transaction as the payment insert (the
        // outbox pattern from common-lib): if this transaction rolls back,
        // no PAYMENT_CONFIRMED event is left behind for a payment that
        // doesn't actually exist.
        eventPublisher.publish("application-service", "PAYMENT_CONFIRMED", Map.of(
                "paymentId", payment.getId(),
                "candidateId", candidateId,
                "amountPaise", EXAM_FEE_PAISE,
                "districtPreference", candidate.getDistrictPreference(),
                "accessibilityNeeds", candidate.isAccessibilityNeeds(),
                "confirmedAt", confirmedAt.toString()
        ));

        return payment;
    }
}
