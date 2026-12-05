package com.parikshahub.scoringresultsservice.results;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.util.List;

@Service
public class ResultPublicationService {

    // Same advisory-lock technique as AllocationService/ScoringService, with
    // its own constant so a publication check never contends with those.
    private static final long PUBLICATION_LOCK_KEY = 42_003L;

    private final Clock clock;
    private final JdbcTemplate jdbcTemplate;
    private final PublicationScheduleRepository scheduleRepository;
    private final PublishedScoreRepository publishedScoreRepository;

    public ResultPublicationService(Clock clock,
                                     JdbcTemplate jdbcTemplate,
                                     PublicationScheduleRepository scheduleRepository,
                                     PublishedScoreRepository publishedScoreRepository) {
        this.clock = clock;
        this.jdbcTemplate = jdbcTemplate;
        this.scheduleRepository = scheduleRepository;
        this.publishedScoreRepository = publishedScoreRepository;
    }

    public long schedulePublication(String answerKeyVersion, Instant scheduledAt) {
        return scheduleRepository.insert(answerKeyVersion, scheduledAt);
    }

    /**
     * Runs periodically (and can be triggered early via the /check-now
     * endpoint for demos). Uses clock.instant() - the injectable VirtualClock
     * - rather than letting the SQL query use Postgres's own now(), so a test
     * can control exactly when a schedule becomes "due".
     */
    @Scheduled(fixedDelayString = "${results.publication-check-interval-ms:5000}")
    @Transactional
    public int checkAndPublishDueSchedules() {
        jdbcTemplate.query("SELECT pg_advisory_xact_lock(?)", ps -> ps.setLong(1, PUBLICATION_LOCK_KEY), rs -> null);

        Instant now = clock.instant();
        List<PublicationSchedule> due = scheduleRepository.findDuePending(now);
        int publishedCount = 0;
        for (PublicationSchedule schedule : due) {
            publishedCount += publishOne(schedule);
        }
        return publishedCount;
    }

    private int publishOne(PublicationSchedule schedule) {
        int rows = scheduleRepository.markPublished(schedule.getId());
        if (rows == 0) {
            // Already published by a concurrent check - nothing to do.
            return 0;
        }

        // Bulk-copy every score computed for this version into the isolated
        // results read-model. From this point on, GET /api/results/{id}
        // never needs scoring.scores (or the scoring pipeline) to be running.
        List<Object[]> scores = jdbcTemplate.query(
                "SELECT candidate_id, total_score FROM scoring.scores WHERE answer_key_version = ?",
                (rs, rowNum) -> new Object[]{rs.getLong("candidate_id"), rs.getDouble("total_score")},
                schedule.getAnswerKeyVersion());

        for (Object[] row : scores) {
            long candidateId = (Long) row[0];
            double totalScore = (Double) row[1];
            publishedScoreRepository.insertIfAbsent(candidateId, schedule.getAnswerKeyVersion(), totalScore);
        }

        return scores.size();
    }
}
