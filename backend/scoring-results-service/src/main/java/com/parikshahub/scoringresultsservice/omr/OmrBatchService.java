package com.parikshahub.scoringresultsservice.omr;

import com.parikshahub.common.events.EventPublisher;
import com.parikshahub.common.storage.ObjectStorageClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Map;
import java.util.Optional;

@Service
public class OmrBatchService {

    private final OmrBatchRepository omrBatchRepository;
    private final ObjectStorageClient objectStorageClient;
    private final EventPublisher eventPublisher;

    public OmrBatchService(OmrBatchRepository omrBatchRepository,
                            ObjectStorageClient objectStorageClient,
                            EventPublisher eventPublisher) {
        this.omrBatchRepository = omrBatchRepository;
        this.objectStorageClient = objectStorageClient;
        this.eventPublisher = eventPublisher;
    }

    @Transactional
    public OmrBatch upload(String originalFilename, byte[] content) {
        String sha256 = sha256Hex(content);

        // Dedupe check comes first, before touching storage at all: if this
        // exact file was already uploaded (e.g. a client retry after a
        // network timeout), we don't re-upload or re-queue processing.
        Optional<OmrBatch> existing = omrBatchRepository.findBySha256(sha256);
        if (existing.isPresent()) {
            return existing.get();
        }

        String storageKey = "omr-batches/%s.bin".formatted(sha256);
        // The storage key is content-addressed (derived from the hash), so
        // if a previous attempt uploaded the file but crashed before the
        // database insert below committed, uploading again here is a safe
        // overwrite of identical bytes at the same key - not a duplicate.
        objectStorageClient.putObject(storageKey, content, "application/octet-stream");

        Optional<Long> insertedId = omrBatchRepository.insertIfAbsent(sha256, originalFilename, storageKey);
        long id = insertedId.orElseGet(() ->
                omrBatchRepository.findBySha256(sha256)
                        .orElseThrow(() -> new IllegalStateException("Batch insert conflicted but no row was found"))
                        .getId());

        if (insertedId.isPresent()) {
            eventPublisher.publish("scoring-results-service", "OMR_BATCH_UPLOADED", Map.of(
                    "batchId", id,
                    "storageKey", storageKey
            ));
        }

        OmrBatch batch = new OmrBatch();
        batch.setId(id);
        batch.setFileSha256(sha256);
        batch.setOriginalFilename(originalFilename);
        batch.setStorageKey(storageKey);
        batch.setStatus("UPLOADED");
        return batch;
    }

    private String sha256Hex(byte[] content) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(content);
            StringBuilder hex = new StringBuilder();
            for (byte b : hash) {
                hex.append(String.format("%02x", b));
            }
            return hex.toString();
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 is not available on this JVM", ex);
        }
    }
}
