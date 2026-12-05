package com.parikshahub.scoringresultsservice.omr;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.parikshahub.common.events.EventPoller;
import com.parikshahub.common.storage.ObjectStorageClient;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;

/**
 * Parses an uploaded OMR batch and records one response per line. A real
 * exam would scan bubble sheets with image recognition; here (and this is a
 * deliberate simplification for this project) a batch file is treated as a
 * plain CSV of pre-digitized responses, one per line:
 *   candidateId,questionId,selectedOption
 *
 * Crash-resilience: if this handler fails partway through a large batch,
 * EventPoller retries the whole event later. Re-parsing from scratch is
 * safe because OmrResponseRepository.insertIfAbsent() is idempotent per
 * (candidate_id, question_id) - already-recorded rows are just skipped.
 */
@Component
public class OmrBatchUploadedEventHandler implements EventPoller.EventHandler {

    private static final Logger log = LoggerFactory.getLogger(OmrBatchUploadedEventHandler.class);

    private final ObjectMapper objectMapper;
    private final ObjectStorageClient objectStorageClient;
    private final OmrBatchRepository omrBatchRepository;
    private final OmrResponseRepository omrResponseRepository;

    public OmrBatchUploadedEventHandler(ObjectMapper objectMapper,
                                         ObjectStorageClient objectStorageClient,
                                         OmrBatchRepository omrBatchRepository,
                                         OmrResponseRepository omrResponseRepository) {
        this.objectMapper = objectMapper;
        this.objectStorageClient = objectStorageClient;
        this.omrBatchRepository = omrBatchRepository;
        this.omrResponseRepository = omrResponseRepository;
    }

    @Override
    public String getTopic() {
        return "OMR_BATCH_UPLOADED";
    }

    @Override
    public void handle(EventPoller.EventRecord event) throws Exception {
        JsonNode payload = objectMapper.readTree(event.payloadJson());
        long batchId = payload.get("batchId").asLong();
        String storageKey = payload.get("storageKey").asText();

        OmrBatch batch = omrBatchRepository.findById(batchId)
                .orElseThrow(() -> new IllegalStateException("No batch found for id " + batchId));
        if ("PROCESSED".equals(batch.getStatus())) {
            log.info("Batch {} is already PROCESSED - ignoring redelivered event {}", batchId, event.id());
            return;
        }

        byte[] content = objectStorageClient.getObject(storageKey);
        String text = new String(content, StandardCharsets.UTF_8);

        int lineNumber = 0;
        for (String line : text.split("\n")) {
            lineNumber++;
            String trimmed = line.trim();
            if (trimmed.isEmpty()) {
                continue;
            }

            String[] parts = trimmed.split(",");
            if (parts.length != 3) {
                log.warn("Skipping malformed line {} in batch {}: {}", lineNumber, batchId, trimmed);
                continue;
            }

            long candidateId = Long.parseLong(parts[0].trim());
            String questionId = parts[1].trim();
            String selectedOption = parts[2].trim();
            omrResponseRepository.insertIfAbsent(batchId, candidateId, questionId, selectedOption);
        }

        omrBatchRepository.markProcessed(batchId);
    }
}
