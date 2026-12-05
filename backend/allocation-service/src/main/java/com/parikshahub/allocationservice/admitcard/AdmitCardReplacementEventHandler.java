package com.parikshahub.allocationservice.admitcard;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.parikshahub.common.events.EventPoller;
import org.springframework.stereotype.Component;

/**
 * Reacts to ADMIT_CARD_REPLACEMENT_REQUESTED events (published at HIGH
 * priority by AdmitCardReplacementService) and generates the next-version
 * admit card. By the time this runs, the old card is already INVALID -
 * AdmitCardReplacementService flips that synchronously before publishing
 * this event, so there is never a window where an old, still-ACTIVE card
 * and a freshly generated new one both look valid.
 */
@Component
public class AdmitCardReplacementEventHandler implements EventPoller.EventHandler {

    private final ObjectMapper objectMapper;
    private final AdmitCardGenerationService generationService;

    public AdmitCardReplacementEventHandler(ObjectMapper objectMapper, AdmitCardGenerationService generationService) {
        this.objectMapper = objectMapper;
        this.generationService = generationService;
    }

    @Override
    public String getTopic() {
        return "ADMIT_CARD_REPLACEMENT_REQUESTED";
    }

    @Override
    public void handle(EventPoller.EventRecord event) throws Exception {
        JsonNode payload = objectMapper.readTree(event.payloadJson());
        long candidateId = payload.get("candidateId").asLong();
        long seatId = payload.get("seatId").asLong();
        int version = payload.get("version").asInt();

        generationService.generate(candidateId, seatId, version);
    }
}
