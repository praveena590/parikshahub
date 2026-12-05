package com.parikshahub.scoringresultsservice.scoring;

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
public class ScoreRepository {

    private final JdbcTemplate jdbcTemplate;

    public ScoreRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    /**
     * Candidates who have at least one recorded OMR response but no score
     * row yet for this answer key version - the anti-join (same technique as
     * AllocationService's candidate query) is what makes a scoring run
     * resumable: re-running it only scores whoever is left.
     */
    public List<Long> findUnscoredCandidateIds(String version) {
        return jdbcTemplate.queryForList(
                "SELECT DISTINCT r.candidate_id " +
                "FROM scoring.omr_responses r " +
                "LEFT JOIN scoring.scores s " +
                "  ON s.candidate_id = r.candidate_id AND s.answer_key_version = ? " +
                "WHERE s.id IS NULL " +
                "ORDER BY r.candidate_id",
                Long.class, version);
    }

    /**
     * Inserts a score unless this candidate already has one for this
     * version. ON CONFLICT (candidate_id, answer_key_version) DO NOTHING is
     * what keeps a score immutable once computed - a redelivered or
     * re-triggered scoring run can never silently change a published score.
     */
    public Optional<Long> insertIfAbsent(long candidateId, String version, double totalScore) {
        KeyHolder keyHolder = new GeneratedKeyHolder();
        int rowsAffected = jdbcTemplate.update(connection -> {
            PreparedStatement ps = connection.prepareStatement(
                    "INSERT INTO scoring.scores (candidate_id, answer_key_version, total_score) " +
                    "VALUES (?, ?, ?) " +
                    "ON CONFLICT (candidate_id, answer_key_version) DO NOTHING",
                    Statement.RETURN_GENERATED_KEYS);
            ps.setLong(1, candidateId);
            ps.setString(2, version);
            ps.setDouble(3, totalScore);
            return ps;
        }, keyHolder);

        if (rowsAffected == 0) {
            return Optional.empty();
        }
        return Optional.of(((Number) keyHolder.getKeys().get("id")).longValue());
    }

    public Optional<Score> findByCandidateAndVersion(long candidateId, String version) {
        List<Score> rows = jdbcTemplate.query(
                "SELECT id, candidate_id, answer_key_version, total_score " +
                "FROM scoring.scores WHERE candidate_id = ? AND answer_key_version = ?",
                this::mapRow, candidateId, version);
        return rows.stream().findFirst();
    }

    private Score mapRow(ResultSet rs, int rowNum) throws SQLException {
        Score score = new Score();
        score.setId(rs.getLong("id"));
        score.setCandidateId(rs.getLong("candidate_id"));
        score.setAnswerKeyVersion(rs.getString("answer_key_version"));
        score.setTotalScore(rs.getDouble("total_score"));
        return score;
    }
}
