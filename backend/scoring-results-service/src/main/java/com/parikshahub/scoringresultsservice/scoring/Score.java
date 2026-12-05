package com.parikshahub.scoringresultsservice.scoring;

/** Plain data holder for one row in scoring.scores. */
public class Score {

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
