package com.parikshahub.notifyservice.webhook;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.stereotype.Repository;

import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.List;
import java.util.Optional;

@Repository
public class WebhookDeliveryRepository {

    private final JdbcTemplate jdbcTemplate;

    public WebhookDeliveryRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    public long insert(long subscriptionId, String eventType, String payloadJson) {
        KeyHolder keyHolder = new GeneratedKeyHolder();
        jdbcTemplate.update(connection -> {
            PreparedStatement ps = connection.prepareStatement(
                    "INSERT INTO notify.webhook_deliveries (subscription_id, event_type, payload) " +
                    "VALUES (?, ?, ?::jsonb)",
                    Statement.RETURN_GENERATED_KEYS);
            ps.setLong(1, subscriptionId);
            ps.setString(2, eventType);
            ps.setString(3, payloadJson);
            return ps;
        }, keyHolder);
        return ((Number) keyHolder.getKeys().get("id")).longValue();
    }

    public Optional<WebhookDelivery> findById(long id) {
        // payload::text so we get back exactly the JSON string Postgres
        // stored - we sign and send that same string, so it doesn't matter
        // whether JSONB storage reformats whitespace from what we inserted.
        List<WebhookDelivery> rows = jdbcTemplate.query(
                "SELECT id, subscription_id, event_type, payload::text AS payload, status " +
                "FROM notify.webhook_deliveries WHERE id = ?",
                this::mapRow, id);
        return rows.stream().findFirst();
    }

    /** CAS guard: a delivery is only ever marked DELIVERED once, even if its event is redelivered. */
    public int markDelivered(long id) {
        return jdbcTemplate.update(
                "UPDATE notify.webhook_deliveries SET status = 'DELIVERED' WHERE id = ? AND status != 'DELIVERED'",
                id);
    }

    private WebhookDelivery mapRow(ResultSet rs, int rowNum) throws SQLException {
        WebhookDelivery delivery = new WebhookDelivery();
        delivery.setId(rs.getLong("id"));
        delivery.setSubscriptionId(rs.getLong("subscription_id"));
        delivery.setEventType(rs.getString("event_type"));
        delivery.setPayloadJson(rs.getString("payload"));
        delivery.setStatus(rs.getString("status"));
        return delivery;
    }
}
