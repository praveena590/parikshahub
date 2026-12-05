package com.parikshahub.scoringresultsservice.results;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.stereotype.Repository;

import java.sql.PreparedStatement;
import java.sql.Statement;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;

@Repository
public class PublicationScheduleRepository {

    private final JdbcTemplate jdbcTemplate;

    public PublicationScheduleRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    public long insert(String answerKeyVersion, Instant scheduledAt) {
        KeyHolder keyHolder = new GeneratedKeyHolder();
        jdbcTemplate.update(connection -> {
            PreparedStatement ps = connection.prepareStatement(
                    "INSERT INTO results.publication_schedules (answer_key_version, scheduled_at) VALUES (?, ?)",
                    Statement.RETURN_GENERATED_KEYS);
            ps.setString(1, answerKeyVersion);
            ps.setTimestamp(2, Timestamp.from(scheduledAt));
            return ps;
        }, keyHolder);
        return ((Number) keyHolder.getKeys().get("id")).longValue();
    }

    /**
     * Schedules that are due as of `asOf` and not yet published. `asOf` is
     * passed in from the caller (VirtualClock.instant()) rather than this
     * query using Postgres's own now() - that is what makes scheduled
     * publication testable: a test can freeze the clock before the
     * scheduled time, assert nothing is due, then advance it past the
     * scheduled time and assert the same schedule is now due, all without
     * waiting in real time or touching the database's clock.
     */
    public List<PublicationSchedule> findDuePending(Instant asOf) {
        return jdbcTemplate.query(
                "SELECT id, answer_key_version, scheduled_at, published " +
                "FROM results.publication_schedules " +
                "WHERE published = false AND scheduled_at <= ? " +
                "ORDER BY scheduled_at ASC",
                (rs, rowNum) -> {
                    PublicationSchedule schedule = new PublicationSchedule();
                    schedule.setId(rs.getLong("id"));
                    schedule.setAnswerKeyVersion(rs.getString("answer_key_version"));
                    schedule.setScheduledAt(rs.getTimestamp("scheduled_at").toInstant());
                    schedule.setPublished(rs.getBoolean("published"));
                    return schedule;
                },
                Timestamp.from(asOf));
    }

    /** CAS guard: a schedule is only ever published once, even under concurrent or redelivered checks. */
    public int markPublished(long id) {
        return jdbcTemplate.update(
                "UPDATE results.publication_schedules SET published = true WHERE id = ? AND published = false",
                id);
    }
}
