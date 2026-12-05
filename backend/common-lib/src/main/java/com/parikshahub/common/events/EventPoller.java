package com.parikshahub.common.events;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Background worker (the other half of the outbox pattern) that each service
 * runs to process rows from broker.events. A service registers interest in a
 * topic by exposing a Spring bean that implements EventPoller.EventHandler;
 * this class finds all such beans and dispatches claimed events to them.
 *
 * The service's main application class must add @EnableScheduling for the
 * @Scheduled method below to actually run.
 */
@Component
public class EventPoller {

    private static final Logger log = LoggerFactory.getLogger(EventPoller.class);

    // How many events we grab from the queue in one poll cycle.
    private static final int BATCH_SIZE = 20;

    private final JdbcTemplate jdbcTemplate;
    private final TransactionTemplate transactionTemplate;
    private final Map<String, EventHandler> handlersByTopic = new HashMap<>();
    // Precomputed once: the exact topics this service instance can handle,
    // and a matching "?,?,?" placeholder string for the IN clause below.
    private final List<String> knownTopics;
    private final String topicPlaceholders;

    public EventPoller(JdbcTemplate jdbcTemplate,
                        PlatformTransactionManager transactionManager,
                        List<EventHandler> handlers) {
        this.jdbcTemplate = jdbcTemplate;
        this.transactionTemplate = new TransactionTemplate(transactionManager);
        for (EventHandler handler : handlers) {
            handlersByTopic.put(handler.getTopic(), handler);
        }
        this.knownTopics = new ArrayList<>(handlersByTopic.keySet());
        this.topicPlaceholders = String.join(",", knownTopics.stream().map(t -> "?").toList());
    }

    @Scheduled(fixedDelayString = "${broker.poll-interval-ms:1000}")
    public void pollAndProcess() {
        for (EventRecord event : claimBatch()) {
            processOne(event);
        }
    }

    /**
     * Step 1 - claim a batch of PENDING events in one short transaction.
     * The CTE + RETURNING combines "pick eligible rows" and "mark them
     * PROCESSING" into a single statement, so the FOR UPDATE SKIP LOCKED
     * lock is held only for the instant it takes to flip their status -
     * not while the (possibly slow) handler code below runs.
     *
     * FOR UPDATE SKIP LOCKED is what makes this safe to run from multiple
     * service instances at once: a row another poller has already locked is
     * simply skipped instead of making this poller wait for it.
     *
     * broker.events is one shared table across every service, so the WHERE
     * clause also filters to topic IN (<this service's own handler topics>).
     * Without that filter, a service with no handlers at all (one that only
     * publishes events, like application-service) would still claim rows
     * meant for other services, find no matching handler, and strand them in
     * PROCESSING forever - this is what actually makes the shared queue safe
     * to use from multiple independent services.
     */
    private List<EventRecord> claimBatch() {
        if (knownTopics.isEmpty()) {
            // This service doesn't consume any events - nothing to claim,
            // and no point running the query at all.
            return List.of();
        }

        String sql =
                "WITH claimed AS ( " +
                "    SELECT id FROM broker.events " +
                "    WHERE status = 'PENDING' AND available_at <= now() AND topic IN (" + topicPlaceholders + ") " +
                "    ORDER BY priority DESC, created_at ASC " +
                "    LIMIT ? " +
                "    FOR UPDATE SKIP LOCKED " +
                ") " +
                "UPDATE broker.events e " +
                "SET status = 'PROCESSING', attempts = attempts + 1, updated_at = now() " +
                "FROM claimed " +
                "WHERE e.id = claimed.id " +
                "RETURNING e.id, e.topic, e.payload, e.attempts, e.max_attempts, e.correlation_id";

        Object[] args = new Object[knownTopics.size() + 1];
        for (int i = 0; i < knownTopics.size(); i++) {
            args[i] = knownTopics.get(i);
        }
        args[knownTopics.size()] = BATCH_SIZE;

        return transactionTemplate.execute(status -> jdbcTemplate.query(sql, rowMapper(), args));
    }

    /**
     * Step 2 - run the matching handler for one event, in its own
     * transaction, and record the outcome: DONE, retried later with
     * backoff, or DEAD once max_attempts is reached.
     */
    private void processOne(EventRecord event) {
        EventHandler handler = handlersByTopic.get(event.topic());
        if (handler == null) {
            log.warn("No handler registered for topic '{}' - leaving event {} as PROCESSING for manual inspection",
                    event.topic(), event.id());
            return;
        }

        transactionTemplate.executeWithoutResult(status -> {
            try {
                handler.handle(event);
                jdbcTemplate.update(
                        "UPDATE broker.events SET status = 'DONE', updated_at = now() WHERE id = ?",
                        event.id());
            } catch (Exception ex) {
                log.error("Handler for topic '{}' failed on event {}: {}", event.topic(), event.id(), ex.getMessage());
                handleFailure(event, ex);
            }
        });
    }

    private void handleFailure(EventRecord event, Exception ex) {
        if (event.attempts() >= event.maxAttempts()) {
            jdbcTemplate.update(
                    "UPDATE broker.events SET status = 'DEAD', last_error = ?, updated_at = now() WHERE id = ?",
                    ex.getMessage(), event.id());
        } else {
            // Exponential backoff: wait longer after each failed attempt before retrying.
            long backoffSeconds = (long) Math.pow(2, event.attempts());
            jdbcTemplate.update(
                    "UPDATE broker.events " +
                    "SET status = 'PENDING', available_at = now() + (? || ' seconds')::interval, " +
                    "    last_error = ?, updated_at = now() " +
                    "WHERE id = ?",
                    backoffSeconds, ex.getMessage(), event.id());
        }
    }

    private RowMapper<EventRecord> rowMapper() {
        return (rs, rowNum) -> new EventRecord(
                rs.getLong("id"),
                rs.getString("topic"),
                rs.getString("payload"),
                rs.getInt("attempts"),
                rs.getInt("max_attempts"),
                rs.getString("correlation_id"));
    }

    /** Implemented by each service for every event topic it wants to react to. */
    public interface EventHandler {
        String getTopic();

        void handle(EventRecord event) throws Exception;
    }

    /** A single claimed row from broker.events, handed to the matching EventHandler. */
    public record EventRecord(long id, String topic, String payloadJson, int attempts, int maxAttempts, String correlationId) {
    }
}
