package com.parikshahub.scoringresultsservice.scoring;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public class NormalisationLogRepository {

    private final JdbcTemplate jdbcTemplate;

    public NormalisationLogRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    public void batchInsert(long scoreId, List<NormalisationEntry> entries) {
        jdbcTemplate.batchUpdate(
                "INSERT INTO scoring.normalisation_log (score_id, question_id, reason, marks_awarded) " +
                "VALUES (?, ?, ?, ?)",
                entries.stream()
                        .map(entry -> new Object[]{scoreId, entry.questionId(), entry.reason(), entry.marksAwarded()})
                        .toList());
    }

    public List<NormalisationLogEntryView> findByScoreId(long scoreId) {
        return jdbcTemplate.query(
                "SELECT question_id, reason, marks_awarded FROM scoring.normalisation_log " +
                "WHERE score_id = ? ORDER BY question_id",
                (rs, rowNum) -> new NormalisationLogEntryView(
                        rs.getString("question_id"),
                        rs.getString("reason"),
                        rs.getDouble("marks_awarded")),
                scoreId);
    }
}
