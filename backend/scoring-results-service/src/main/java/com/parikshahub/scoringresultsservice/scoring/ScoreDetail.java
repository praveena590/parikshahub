package com.parikshahub.scoringresultsservice.scoring;

import java.util.List;

public record ScoreDetail(Score score, List<NormalisationLogEntryView> normalisation) {
}
