package com.parikshahub.scoringresultsservice.scoring;

/** One row of the normalisation audit trail, as returned by the API. */
public record NormalisationLogEntryView(String questionId, String reason, double marksAwarded) {
}
