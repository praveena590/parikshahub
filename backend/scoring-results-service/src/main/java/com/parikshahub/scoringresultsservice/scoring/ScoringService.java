package com.parikshahub.scoringresultsservice.scoring;

import com.parikshahub.scoringresultsservice.answerkey.AnswerKey;
import com.parikshahub.scoringresultsservice.answerkey.AnswerKeyRepository;
import com.parikshahub.scoringresultsservice.omr.OmrResponseRepository;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
public class ScoringService {

    // Marking scheme, in marks per question.
    private static final double MARKS_CORRECT = 2.0;
    private static final double MARKS_INCORRECT = -0.5;
    private static final double MARKS_UNANSWERED = 0.0;
    private static final double MARKS_DROPPED = 2.0; // full marks to everyone, regardless of their answer

    private static final Set<String> VALID_VERSIONS = Set.of("v1", "v2");

    // Arbitrary fixed key for the scoring-run advisory lock - same technique
    // AllocationService uses for allocation runs, with a different constant
    // so the two kinds of run never contend with each other.
    private static final long SCORING_RUN_LOCK_KEY = 42_002L;

    private final JdbcTemplate jdbcTemplate;
    private final AnswerKeyRepository answerKeyRepository;
    private final OmrResponseRepository omrResponseRepository;
    private final ScoreRepository scoreRepository;
    private final NormalisationLogRepository normalisationLogRepository;

    public ScoringService(JdbcTemplate jdbcTemplate,
                           AnswerKeyRepository answerKeyRepository,
                           OmrResponseRepository omrResponseRepository,
                           ScoreRepository scoreRepository,
                           NormalisationLogRepository normalisationLogRepository) {
        this.jdbcTemplate = jdbcTemplate;
        this.answerKeyRepository = answerKeyRepository;
        this.omrResponseRepository = omrResponseRepository;
        this.scoreRepository = scoreRepository;
        this.normalisationLogRepository = normalisationLogRepository;
    }

    @Transactional
    public ScoringRunResult runScoring(String version) {
        if (!VALID_VERSIONS.contains(version)) {
            throw new IllegalArgumentException("version must be v1 or v2, was: " + version);
        }

        // Same advisory-lock technique as AllocationService: blocks a second
        // concurrent scoring run instead of letting both race to insert the
        // same candidate's score.
        jdbcTemplate.query("SELECT pg_advisory_xact_lock(?)", ps -> ps.setLong(1, SCORING_RUN_LOCK_KEY), rs -> null);

        List<AnswerKey> answerKeyEntries = answerKeyRepository.findByVersion(version);
        if (answerKeyEntries.isEmpty()) {
            throw new IllegalStateException("No answer key has been published for version " + version);
        }
        Map<String, AnswerKey> answerKeyByQuestion = answerKeyEntries.stream()
                .collect(Collectors.toMap(AnswerKey::getQuestionId, Function.identity()));

        List<Long> candidateIds = scoreRepository.findUnscoredCandidateIds(version);
        int scoredCount = 0;
        for (long candidateId : candidateIds) {
            if (scoreOneCandidate(candidateId, version, answerKeyByQuestion)) {
                scoredCount++;
            }
        }
        return new ScoringRunResult(scoredCount);
    }

    /** Returns true if this call actually computed and stored a new score. */
    private boolean scoreOneCandidate(long candidateId, String version, Map<String, AnswerKey> answerKeyByQuestion) {
        Map<String, String> responses = omrResponseRepository.findByCandidateId(candidateId);

        List<NormalisationEntry> entries = new ArrayList<>();
        double totalScore = 0.0;

        for (AnswerKey key : answerKeyByQuestion.values()) {
            String selected = responses.get(key.getQuestionId());
            double marks;
            String reason;

            if (key.isDropped()) {
                // Normalisation: a dropped question awards full marks to
                // every candidate, regardless of what they answered.
                marks = MARKS_DROPPED;
                reason = "DROPPED";
            } else if (selected == null) {
                marks = MARKS_UNANSWERED;
                reason = "UNANSWERED";
            } else if (key.isMultiCorrect()) {
                // Normalisation: a multi-correct question accepts any option
                // in its accepted list, not only the original single answer.
                Set<String> accepted = parseAcceptedOptions(key.getAcceptedOptions());
                if (accepted.contains(selected)) {
                    marks = MARKS_CORRECT;
                    reason = "MULTI_CORRECT";
                } else {
                    marks = MARKS_INCORRECT;
                    reason = "INCORRECT";
                }
            } else if (selected.equals(key.getCorrectOption())) {
                marks = MARKS_CORRECT;
                reason = "CORRECT";
            } else {
                marks = MARKS_INCORRECT;
                reason = "INCORRECT";
            }

            totalScore += marks;
            entries.add(new NormalisationEntry(key.getQuestionId(), reason, marks));
        }

        Optional<Long> scoreId = scoreRepository.insertIfAbsent(candidateId, version, totalScore);
        if (scoreId.isEmpty()) {
            // Already scored (e.g. a concurrent run won the race) - the
            // score is immutable once written, so we don't log again either.
            return false;
        }

        normalisationLogRepository.batchInsert(scoreId.get(), entries);
        return true;
    }

    private Set<String> parseAcceptedOptions(String acceptedOptions) {
        if (acceptedOptions == null || acceptedOptions.isBlank()) {
            return Set.of();
        }
        Set<String> result = new HashSet<>();
        for (String option : acceptedOptions.split(",")) {
            result.add(option.trim());
        }
        return result;
    }
}
