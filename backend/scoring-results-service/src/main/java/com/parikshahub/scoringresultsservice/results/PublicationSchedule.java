package com.parikshahub.scoringresultsservice.results;

import java.time.Instant;

/** Plain data holder for one row in results.publication_schedules. */
public class PublicationSchedule {

    private Long id;
    private String answerKeyVersion;
    private Instant scheduledAt;
    private boolean published;

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getAnswerKeyVersion() {
        return answerKeyVersion;
    }

    public void setAnswerKeyVersion(String answerKeyVersion) {
        this.answerKeyVersion = answerKeyVersion;
    }

    public Instant getScheduledAt() {
        return scheduledAt;
    }

    public void setScheduledAt(Instant scheduledAt) {
        this.scheduledAt = scheduledAt;
    }

    public boolean isPublished() {
        return published;
    }

    public void setPublished(boolean published) {
        this.published = published;
    }
}
