package com.parikshahub.scoringresultsservice.answerkey;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;

@Repository
public class AnswerKeyRepository {

    private final JdbcTemplate jdbcTemplate;

    public AnswerKeyRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    /**
     * Inserts one answer-key row unless this exact (question_id, version)
     * already exists - publishing the same version twice (e.g. a retried
     * request) is a harmless no-op rather than an error, but an existing
     * version's row is never silently overwritten either.
     */
    public void insertIfAbsent(String questionId, String version, String correctOption,
                                boolean dropped, boolean multiCorrect, String acceptedOptions) {
        jdbcTemplate.update(
                "INSERT INTO scoring.answer_keys " +
                "(question_id, version, correct_option, is_dropped, is_multi_correct, accepted_options) " +
                "VALUES (?, ?, ?, ?, ?, ?) " +
                "ON CONFLICT (question_id, version) DO NOTHING",
                questionId, version, correctOption, dropped, multiCorrect, acceptedOptions);
    }

    public List<AnswerKey> findByVersion(String version) {
        return jdbcTemplate.query(
                "SELECT id, question_id, version, correct_option, is_dropped, is_multi_correct, accepted_options " +
                "FROM scoring.answer_keys WHERE version = ? ORDER BY question_id",
                this::mapRow, version);
    }

    private AnswerKey mapRow(ResultSet rs, int rowNum) throws SQLException {
        AnswerKey key = new AnswerKey();
        key.setId(rs.getLong("id"));
        key.setQuestionId(rs.getString("question_id"));
        key.setVersion(rs.getString("version"));
        key.setCorrectOption(rs.getString("correct_option"));
        key.setDropped(rs.getBoolean("is_dropped"));
        key.setMultiCorrect(rs.getBoolean("is_multi_correct"));
        key.setAcceptedOptions(rs.getString("accepted_options"));
        return key;
    }
}
