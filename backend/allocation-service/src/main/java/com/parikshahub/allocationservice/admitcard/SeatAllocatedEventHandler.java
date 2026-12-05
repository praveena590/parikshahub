package com.parikshahub.allocationservice.admitcard;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.parikshahub.common.events.EventPoller;
import org.springframework.stereotype.Component;

/**
 * Reacts to SEAT_ALLOCATED events published by AllocationService: generates
 * the candidate's first (version 1) admit card. This is the "crash-resilient"
 * piece of invariant 3: the event sits in broker.events until this handler
 * succeeds, so if the service crashes mid-generation, EventPoller just
 * retries it later - no admit card is ever silently skipped.
 */
@Component
public class SeatAllocatedEventHandler implements EventPoller.EventHandler {

    private static final int FIRST_VERSION = 1;

    private final ObjectMapper objectMapper;
    private final AdmitCardGenerationService generationService;

    public SeatAllocatedEventHandler(ObjectMapper objectMapper, AdmitCardGenerationService generationService) {
        this.objectMapper = objectMapper;
        this.generationService = generationService;
    }

    @Override
    public String getTopic() {
        return "SEAT_ALLOCATED";
    }

    @Override
    public void handle(EventPoller.EventRecord event) throws Exception {
        JsonNode payload = objectMapper.readTree(event.payloadJson());
        long candidateId = payload.get("candidateId").asLong();
        long seatId = payload.get("seatId").asLong();

        generationService.generate(candidateId, seatId, FIRST_VERSION);
    }
}
