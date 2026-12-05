package com.parikshahub.scoringresultsservice.results;

/** Plain data holder for one row in results.published_scores. */
public class PublishedScore {

    private Long id;
    private long candidateId;
    private String answerKeyVersion;
    private double totalScore;

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public long getCandidateId() {
        return candidateId;
    }

    public void setCandidateId(long candidateId) {
        this.candidateId = candidateId;
    }

    public String getAnswerKeyVersion() {
        return answerKeyVersion;
    }

    public void setAnswerKeyVersion(String answerKeyVersion) {
        this.answerKeyVersion = answerKeyVersion;
    }

    public double getTotalScore() {
        return totalScore;
    }

    public void setTotalScore(double totalScore) {
        this.totalScore = totalScore;
    }
}
