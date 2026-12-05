package com.parikshahub.applicationservice.objection;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.stereotype.Repository;

import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;

@Repository
public class ObjectionRepository {

    private final JdbcTemplate jdbcTemplate;

    public ObjectionRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    public Objection insert(long candidateId, String questionId, String reason) {
        KeyHolder keyHolder = new GeneratedKeyHolder();
        jdbcTemplate.update(connection -> {
            PreparedStatement ps = connection.prepareStatement(
                    "INSERT INTO app.objections (candidate_id, question_id, reason) VALUES (?, ?, ?)",
                    Statement.RETURN_GENERATED_KEYS);
            ps.setLong(1, candidateId);
            ps.setString(2, questionId);
            ps.setString(3, reason);
            return ps;
        }, keyHolder);

        Objection objection = new Objection();
        objection.setId(((Number) keyHolder.getKeys().get("id")).longValue());
        objection.setCandidateId(candidateId);
        objection.setQuestionId(questionId);
        objection.setReason(reason);
        objection.setStatus("PENDING");
        return objection;
    }

    public Objection findById(long id) {
        return jdbcTemplate.queryForObject(
                "SELECT id, candidate_id, question_id, reason, status FROM app.objections WHERE id = ?",
                this::mapRow,
                id);
    }

    /**
     * Flips a PENDING objection to UPHELD/REJECTED. The "WHERE status = 'PENDING'"
     * is a compare-and-set: if two resolve requests for the same objection race
     * each other, only the first UPDATE actually changes a row (returns 1); the
     * second sees 0 rows affected and the caller treats it as already resolved
     * instead of resolving it (and possibly refunding it) a second time.
     */
    public int markResolved(long id, String newStatus) {
        return jdbcTemplate.update(
                "UPDATE app.objections SET status = ?, resolved_at = now() WHERE id = ? AND status = 'PENDING'",
                newStatus, id);
    }

    private Objection mapRow(ResultSet rs, int rowNum) throws SQLException {
        Objection objection = new Objection();
        objection.setId(rs.getLong("id"));
        objection.setCandidateId(rs.getLong("candidate_id"));
        objection.setQuestionId(rs.getString("question_id"));
        objection.setReason(rs.getString("reason"));
        objection.setStatus(rs.getString("status"));
        return objection;
    }
}
