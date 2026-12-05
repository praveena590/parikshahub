package com.parikshahub.notifyservice.notification;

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
public class NotificationRepository {

    private final JdbcTemplate jdbcTemplate;

    public NotificationRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    public Optional<Notification> findByIdempotencyKey(String idempotencyKey) {
        List<Notification> rows = jdbcTemplate.query(
                "SELECT id, candidate_id, channel, message, status, idempotency_key " +
                "FROM notify.notifications WHERE idempotency_key = ?",
                this::mapRow, idempotencyKey);
        return rows.stream().findFirst();
    }

    /** Same idempotency-key pattern as PaymentRepository: a retried request never sends twice. */
    public Optional<Long> insertIfAbsent(long candidateId, String channel, String message, String idempotencyKey) {
        KeyHolder keyHolder = new GeneratedKeyHolder();
        int rowsAffected = jdbcTemplate.update(connection -> {
            PreparedStatement ps = connection.prepareStatement(
                    "INSERT INTO notify.notifications (candidate_id, channel, message, idempotency_key) " +
                    "VALUES (?, ?, ?, ?) " +
                    "ON CONFLICT (idempotency_key) DO NOTHING",
                    Statement.RETURN_GENERATED_KEYS);
            ps.setLong(1, candidateId);
            ps.setString(2, channel);
            ps.setString(3, message);
            ps.setString(4, idempotencyKey);
            return ps;
        }, keyHolder);

        if (rowsAffected == 0) {
            return Optional.empty();
        }
        return Optional.of(((Number) keyHolder.getKeys().get("id")).longValue());
    }

    public void markSent(long id, String channel) {
        jdbcTemplate.update(
                "UPDATE notify.notifications SET status = 'SENT', channel = ?, sent_at = now() WHERE id = ?",
                channel, id);
    }

    public void markFailed(long id) {
        jdbcTemplate.update("UPDATE notify.notifications SET status = 'FAILED' WHERE id = ?", id);
    }

    private Notification mapRow(ResultSet rs, int rowNum) throws SQLException {
        Notification notification = new Notification();
        notification.setId(rs.getLong("id"));
        notification.setCandidateId(rs.getLong("candidate_id"));
        notification.setChannel(rs.getString("channel"));
        notification.setMessage(rs.getString("message"));
        notification.setStatus(rs.getString("status"));
        notification.setIdempotencyKey(rs.getString("idempotency_key"));
        return notification;
    }
}
