package com.parikshahub.scoringresultsservice.results;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;
import java.util.Optional;

@Repository
public class PublishedScoreRepository {

    private final JdbcTemplate jdbcTemplate;

    public PublishedScoreRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    /**
     * ON CONFLICT (candidate_id) DO NOTHING means copying scores into the
     * read-model is idempotent: if the publication check runs twice for the
     * same schedule (it shouldn't, because markPublished() is a CAS, but
     * this is a second line of defence), a candidate's published result is
     * never overwritten.
     */
    public void insertIfAbsent(long candidateId, String answerKeyVersion, double totalScore) {
        jdbcTemplate.update(
                "INSERT INTO results.published_scores (candidate_id, answer_key_version, total_score) " +
                "VALUES (?, ?, ?) " +
                "ON CONFLICT (candidate_id) DO NOTHING",
                candidateId, answerKeyVersion, totalScore);
    }

    public Optional<PublishedScore> findByCandidateId(long candidateId) {
        List<PublishedScore> rows = jdbcTemplate.query(
                "SELECT id, candidate_id, answer_key_version, total_score " +
                "FROM results.published_scores WHERE candidate_id = ?",
                this::mapRow, candidateId);
        return rows.stream().findFirst();
    }

    private PublishedScore mapRow(ResultSet rs, int rowNum) throws SQLException {
        PublishedScore score = new PublishedScore();
        score.setId(rs.getLong("id"));
        score.setCandidateId(rs.getLong("candidate_id"));
        score.setAnswerKeyVersion(rs.getString("answer_key_version"));
        score.setTotalScore(rs.getDouble("total_score"));
        return score;
    }
}
