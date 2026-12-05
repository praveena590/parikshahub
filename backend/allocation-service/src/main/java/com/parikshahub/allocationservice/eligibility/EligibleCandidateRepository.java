package com.parikshahub.allocationservice.eligibility;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.stereotype.Repository;

import org.springframework.jdbc.core.RowMapper;

import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

@Repository
public class EligibleCandidateRepository {

    private final JdbcTemplate jdbcTemplate;

    public EligibleCandidateRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    /**
     * Inserts an eligible-candidate row unless one already exists for this
     * candidate. ON CONFLICT (candidate_id) DO NOTHING, backed by the UNIQUE
     * constraint in init.sql, is what makes processing a redelivered
     * PAYMENT_CONFIRMED event safe: the second delivery is a no-op instead of
     * creating a duplicate (and, eventually, a duplicate seat allocation).
     */
    public Optional<Long> insertIfAbsent(long candidateId, String districtPreference,
                                          boolean requiresAccessibility, Instant paymentConfirmedAt) {
        KeyHolder keyHolder = new GeneratedKeyHolder();
        int rowsAffected = jdbcTemplate.update(connection -> {
            PreparedStatement ps = connection.prepareStatement(
                    "INSERT INTO alloc.eligible_candidates " +
                    "(candidate_id, district_preference, requires_accessibility, payment_confirmed_at) " +
                    "VALUES (?, ?, ?, ?) " +
                    "ON CONFLICT (candidate_id) DO NOTHING",
                    Statement.RETURN_GENERATED_KEYS);
            ps.setLong(1, candidateId);
            ps.setString(2, districtPreference);
            ps.setBoolean(3, requiresAccessibility);
            ps.setTimestamp(4, Timestamp.from(paymentConfirmedAt));
            return ps;
        }, keyHolder);

        if (rowsAffected == 0) {
            return Optional.empty();
        }
        return Optional.of(((Number) keyHolder.getKeys().get("id")).longValue());
    }

    /**
     * Candidates who are eligible (paid) but have no row yet in
     * alloc.allocations, in the exact order the allocation run must process
     * them: district preference, then payment time, then candidate id as a
     * final tie-breaker. Because this ordering has no randomness and no
     * dependency on wall-clock "now", running the allocation algorithm again
     * over the same data always produces the same assignments.
     */
    public List<EligibleCandidate> findUnallocatedOrderedForAllocation() {
        return jdbcTemplate.query(
                "SELECT ec.candidate_id, ec.district_preference, ec.requires_accessibility, ec.payment_confirmed_at " +
                "FROM alloc.eligible_candidates ec " +
                "LEFT JOIN alloc.allocations a ON a.candidate_id = ec.candidate_id " +
                "WHERE a.id IS NULL " +
                "ORDER BY ec.district_preference ASC, ec.payment_confirmed_at ASC, ec.candidate_id ASC",
                rowMapper());
    }

    private RowMapper<EligibleCandidate> rowMapper() {
        return (ResultSet rs, int rowNum) -> {
            EligibleCandidate candidate = new EligibleCandidate();
            candidate.setCandidateId(rs.getLong("candidate_id"));
            candidate.setDistrictPreference(rs.getString("district_preference"));
            candidate.setRequiresAccessibility(rs.getBoolean("requires_accessibility"));
            candidate.setPaymentConfirmedAt(rs.getTimestamp("payment_confirmed_at").toInstant());
            return candidate;
        };
    }
}
