package com.parikshahub.scoringresultsservice.results;

/** Request body for POST /api/publication-schedules. */
public class SchedulePublicationRequest {

    private String answerKeyVersion;
    private String scheduledAt; // ISO-8601 instant, e.g. "2026-06-01T10:00:00Z"

    public String getAnswerKeyVersion() {
        return answerKeyVersion;
    }

    public void setAnswerKeyVersion(String answerKeyVersion) {
        this.answerKeyVersion = answerKeyVersion;
    }

    public String getScheduledAt() {
        return scheduledAt;
    }

    public void setScheduledAt(String scheduledAt) {
        this.scheduledAt = scheduledAt;
    }
}
