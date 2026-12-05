package com.parikshahub.scoringresultsservice.answerkey;

import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Set;

@Service
public class AnswerKeyService {

    private static final Set<String> VALID_VERSIONS = Set.of("v1", "v2");

    private final AnswerKeyRepository answerKeyRepository;

    public AnswerKeyService(AnswerKeyRepository answerKeyRepository) {
        this.answerKeyRepository = answerKeyRepository;
    }

    public void publishVersion(String version, List<AnswerKeyEntry> entries) {
        if (!VALID_VERSIONS.contains(version)) {
            throw new IllegalArgumentException("version must be v1 (provisional) or v2 (revised), was: " + version);
        }
        for (AnswerKeyEntry entry : entries) {
            if (entry.getQuestionId() == null || entry.getQuestionId().isBlank()) {
                throw new IllegalArgumentException("questionId is required for every entry");
            }
            answerKeyRepository.insertIfAbsent(
                    entry.getQuestionId(), version, entry.getCorrectOption(),
                    entry.isDropped(), entry.isMultiCorrect(), entry.getAcceptedOptions());
        }
    }

    public List<AnswerKey> getVersion(String version) {
        return answerKeyRepository.findByVersion(version);
    }
}
