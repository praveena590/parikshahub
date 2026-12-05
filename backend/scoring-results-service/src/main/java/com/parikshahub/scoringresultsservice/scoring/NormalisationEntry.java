package com.parikshahub.scoringresultsservice.scoring;

/** One question's contribution to a candidate's score, and why. */
public record NormalisationEntry(String questionId, String reason, double marksAwarded) {
}
