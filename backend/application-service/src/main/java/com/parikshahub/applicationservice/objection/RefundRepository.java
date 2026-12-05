package com.parikshahub.applicationservice.objection;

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
public class RefundRepository {

    private final JdbcTemplate jdbcTemplate;

    public RefundRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    /**
     * Inserts a refund unless one already exists for this objection.
     * ON CONFLICT (objection_id) DO NOTHING is backed by the UNIQUE
     * constraint on app.refunds.objection_id (see init.sql) - that is the
     * actual "never double-refunded" guarantee, independent of whatever
     * idempotency key the caller sends.
     */
    public Optional<Long> insertIfAbsent(long candidateId, long objectionId, String idempotencyKey, int amountPaise, String status) {
        KeyHolder keyHolder = new GeneratedKeyHolder();
        int rowsAffected = jdbcTemplate.update(connection -> {
            PreparedStatement ps = connection.prepareStatement(
                    "INSERT INTO app.refunds (candidate_id, objection_id, idempotency_key, amount_paise, status) " +
                    "VALUES (?, ?, ?, ?, ?) " +
                    "ON CONFLICT (objection_id) DO NOTHING",
                    Statement.RETURN_GENERATED_KEYS);
            ps.setLong(1, candidateId);
            ps.setLong(2, objectionId);
            ps.setString(3, idempotencyKey);
            ps.setInt(4, amountPaise);
            ps.setString(5, status);
            return ps;
        }, keyHolder);

        if (rowsAffected == 0) {
            return Optional.empty();
        }
        return Optional.of(((Number) keyHolder.getKeys().get("id")).longValue());
    }

    public Optional<Refund> findByObjectionId(long objectionId) {
        List<Refund> rows = jdbcTemplate.query(
                "SELECT id, candidate_id, objection_id, idempotency_key, amount_paise, status " +
                "FROM app.refunds WHERE objection_id = ?",
                this::mapRow,
                objectionId);
        return rows.stream().findFirst();
    }

    private Refund mapRow(ResultSet rs, int rowNum) throws SQLException {
        Refund refund = new Refund();
        refund.setId(rs.getLong("id"));
        refund.setCandidateId(rs.getLong("candidate_id"));
        refund.setObjectionId(rs.getLong("objection_id"));
        refund.setIdempotencyKey(rs.getString("idempotency_key"));
        refund.setAmountPaise(rs.getInt("amount_paise"));
        refund.setStatus(rs.getString("status"));
        return refund;
    }
}
