package com.parikshahub.scoringresultsservice.results;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.util.Map;

@RestController
public class ResultPublicationController {

    private final ResultPublicationService resultPublicationService;
    private final PublishedScoreRepository publishedScoreRepository;

    public ResultPublicationController(ResultPublicationService resultPublicationService,
                                        PublishedScoreRepository publishedScoreRepository) {
        this.resultPublicationService = resultPublicationService;
        this.publishedScoreRepository = publishedScoreRepository;
    }

    @PostMapping("/api/publication-schedules")
    public Map<String, Object> schedule(@RequestBody SchedulePublicationRequest request) {
        long id = resultPublicationService.schedulePublication(
                request.getAnswerKeyVersion(), Instant.parse(request.getScheduledAt()));
        return Map.of("scheduleId", id);
    }

    /** Runs the publication check immediately instead of waiting for the next scheduled poll - handy for demos. */
    @PostMapping("/api/publication-schedules/check-now")
    public Map<String, Object> checkNow() {
        int published = resultPublicationService.checkAndPublishDueSchedules();
        return Map.of("publishedCount", published);
    }

    /** Reads only from the isolated results read-model - works even if the scoring pipeline is stopped. */
    @GetMapping("/api/results/{candidateId}")
    public Map<String, Object> getResult(@PathVariable long candidateId) {
        return publishedScoreRepository.findByCandidateId(candidateId)
                .<Map<String, Object>>map(score -> Map.of(
                        "candidateId", score.getCandidateId(),
                        "answerKeyVersion", score.getAnswerKeyVersion(),
                        "totalScore", score.getTotalScore()))
                .orElse(Map.of("status", "NOT_PUBLISHED"));
    }
}
