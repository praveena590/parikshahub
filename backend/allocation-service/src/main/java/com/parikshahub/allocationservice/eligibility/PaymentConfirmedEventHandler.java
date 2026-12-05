package com.parikshahub.allocationservice.eligibility;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.parikshahub.common.events.EventPoller;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.Optional;

/**
 * Reacts to PAYMENT_CONFIRMED events published by application-service (see
 * PaymentService.recordPayment). This is the only way allocation-service
 * learns about a candidate - it never queries the app schema directly.
 * Registering this as a Spring bean is all that's needed for common-lib's
 * EventPoller to pick it up and start routing matching events to it.
 */
@Component
public class PaymentConfirmedEventHandler implements EventPoller.EventHandler {

    private static final Logger log = LoggerFactory.getLogger(PaymentConfirmedEventHandler.class);

    private final ObjectMapper objectMapper;
    private final EligibleCandidateRepository eligibleCandidateRepository;

    public PaymentConfirmedEventHandler(ObjectMapper objectMapper,
                                         EligibleCandidateRepository eligibleCandidateRepository) {
        this.objectMapper = objectMapper;
        this.eligibleCandidateRepository = eligibleCandidateRepository;
    }

    @Override
    public String getTopic() {
        return "PAYMENT_CONFIRMED";
    }

    @Override
    public void handle(EventPoller.EventRecord event) throws Exception {
        JsonNode payload = objectMapper.readTree(event.payloadJson());

        long candidateId = payload.get("candidateId").asLong();
        String districtPreference = payload.get("districtPreference").asText();
        boolean requiresAccessibility = payload.get("accessibilityNeeds").asBoolean();
        Instant paymentConfirmedAt = Instant.parse(payload.get("confirmedAt").asText());

        Optional<Long> insertedId = eligibleCandidateRepository.insertIfAbsent(
                candidateId, districtPreference, requiresAccessibility, paymentConfirmedAt);

        if (insertedId.isEmpty()) {
            log.info("Candidate {} was already marked eligible - ignoring redelivered event {}",
                    candidateId, event.id());
        }
    }
}
