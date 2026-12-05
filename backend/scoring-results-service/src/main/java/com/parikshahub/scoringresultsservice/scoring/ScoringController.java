package com.parikshahub.scoringresultsservice.scoring;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class ScoringController {

    private final ScoringService scoringService;
    private final ScoreRepository scoreRepository;
    private final NormalisationLogRepository normalisationLogRepository;

    public ScoringController(ScoringService scoringService,
                              ScoreRepository scoreRepository,
                              NormalisationLogRepository normalisationLogRepository) {
        this.scoringService = scoringService;
        this.scoreRepository = scoreRepository;
        this.normalisationLogRepository = normalisationLogRepository;
    }

    @PostMapping("/api/scoring-runs/{version}")
    public ScoringRunResult run(@PathVariable String version) {
        return scoringService.runScoring(version);
    }

    @GetMapping("/api/scores/{candidateId}/{version}")
    public ScoreDetail get(@PathVariable long candidateId, @PathVariable String version) {
        Score score = scoreRepository.findByCandidateAndVersion(candidateId, version)
                .orElseThrow(() -> new IllegalStateException(
                        "No score for candidate " + candidateId + " under version " + version));
        return new ScoreDetail(score, normalisationLogRepository.findByScoreId(score.getId()));
    }
}
