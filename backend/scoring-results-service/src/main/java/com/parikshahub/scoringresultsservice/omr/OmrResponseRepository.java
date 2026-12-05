package com.parikshahub.scoringresultsservice.omr;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.util.HashMap;
import java.util.Map;

@Repository
public class OmrResponseRepository {

    private final JdbcTemplate jdbcTemplate;

    public OmrResponseRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    /**
     * ON CONFLICT (candidate_id, question_id) DO NOTHING is what makes batch
     * processing safe to redo from scratch: if OmrBatchUploadedEventHandler
     * is retried after a crash (e.g. it inserted half the rows in a batch
     * before failing), re-inserting the already-recorded rows is a no-op
     * instead of a duplicate-key error or a second response per question.
     */
    public void insertIfAbsent(long batchId, long candidateId, String questionId, String selectedOption) {
        jdbcTemplate.update(
                "INSERT INTO scoring.omr_responses (batch_id, candidate_id, question_id, selected_option) " +
                "VALUES (?, ?, ?, ?) " +
                "ON CONFLICT (candidate_id, question_id) DO NOTHING",
                batchId, candidateId, questionId, selectedOption);
    }

    /** questionId -> selectedOption, for one candidate. */
    public Map<String, String> findByCandidateId(long candidateId) {
        Map<String, String> responses = new HashMap<>();
        jdbcTemplate.query(
                "SELECT question_id, selected_option FROM scoring.omr_responses WHERE candidate_id = ?",
                rs -> {
                    responses.put(rs.getString("question_id"), rs.getString("selected_option"));
                },
                candidateId);
        return responses;
    }
}
