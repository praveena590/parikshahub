package com.parikshahub.applicationservice.payment;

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
public class PaymentRepository {

    private final JdbcTemplate jdbcTemplate;

    public PaymentRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    public Optional<Payment> findByIdempotencyKey(String idempotencyKey) {
        List<Payment> rows = jdbcTemplate.query(
                "SELECT id, candidate_id, idempotency_key, amount_paise, status " +
                "FROM app.payments WHERE idempotency_key = ?",
                this::mapRow,
                idempotencyKey);
        return rows.stream().findFirst();
    }

    /**
     * Inserts a payment row unless one with this idempotency_key already
     * exists. ON CONFLICT (idempotency_key) DO NOTHING relies on the UNIQUE
     * constraint on that column (see init.sql): if a payment with this key
     * already exists - e.g. the candidate's request timed out and their
     * client retried it - the insert is silently skipped instead of
     * charging them a second time. Returns empty when that happened, so the
     * caller knows to read back the existing row rather than treat this as
     * a fresh payment.
     */
    public Optional<Long> insertIfAbsent(long candidateId, String idempotencyKey, int amountPaise, String status) {
        KeyHolder keyHolder = new GeneratedKeyHolder();
        int rowsAffected = jdbcTemplate.update(connection -> {
            PreparedStatement ps = connection.prepareStatement(
                    "INSERT INTO app.payments (candidate_id, idempotency_key, amount_paise, status) " +
                    "VALUES (?, ?, ?, ?) " +
                    "ON CONFLICT (idempotency_key) DO NOTHING",
                    Statement.RETURN_GENERATED_KEYS);
            ps.setLong(1, candidateId);
            ps.setString(2, idempotencyKey);
            ps.setInt(3, amountPaise);
            ps.setString(4, status);
            return ps;
        }, keyHolder);

        if (rowsAffected == 0) {
            return Optional.empty();
        }
        return Optional.of(((Number) keyHolder.getKeys().get("id")).longValue());
    }

    private Payment mapRow(ResultSet rs, int rowNum) throws SQLException {
        Payment payment = new Payment();
        payment.setId(rs.getLong("id"));
        payment.setCandidateId(rs.getLong("candidate_id"));
        payment.setIdempotencyKey(rs.getString("idempotency_key"));
        payment.setAmountPaise(rs.getInt("amount_paise"));
        payment.setStatus(rs.getString("status"));
        return payment;
    }
}
