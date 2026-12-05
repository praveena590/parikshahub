package com.parikshahub.common.events;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.MDC;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * Writes an event row into the shared broker.events table (see
 * infra/postgres/init.sql). This is the "outbox" half of the transactional
 * outbox pattern: publish() does NOT open its own transaction, so it must
 * always be called from inside a caller's existing @Transactional method.
 * That way the event row and the business-data row(s) it describes commit
 * or roll back together - if the transaction rolls back, no event is left
 * behind describing something that never actually happened.
 */
@Component
public class EventPublisher {

    private final JdbcTemplate jdbcTemplate;
    private final ObjectMapper objectMapper;

    public EventPublisher(JdbcTemplate jdbcTemplate, ObjectMapper objectMapper) {
        this.jdbcTemplate = jdbcTemplate;
        this.objectMapper = objectMapper;
    }

    /** Publish with default (normal) priority. */
    public void publish(String sourceService, String topic, Object payload) {
        publish(sourceService, topic, payload, 0);
    }

    /**
     * Publish an event. Higher priority values are claimed first by
     * EventPoller - use this for urgent work (e.g. photo updates, centre
     * cancellations) that must jump ahead of bulk/background jobs.
     */
    public void publish(String sourceService, String topic, Object payload, int priority) {
        String correlationId = MDC.get("correlationId");
        String payloadJson;
        try {
            payloadJson = objectMapper.writeValueAsString(payload);
        } catch (Exception ex) {
            throw new IllegalArgumentException("Could not serialize event payload for topic " + topic, ex);
        }

        jdbcTemplate.update(
                "INSERT INTO broker.events (topic, payload, priority, source_service, correlation_id) " +
                "VALUES (?, ?::jsonb, ?, ?, ?)",
                topic, payloadJson, priority, sourceService, correlationId);
    }
}
