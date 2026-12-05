package com.parikshahub.applicationservice.candidate;

import org.springframework.stereotype.Service;

@Service
public class CandidateService {

    private final CandidateRepository candidateRepository;

    public CandidateService(CandidateRepository candidateRepository) {
        this.candidateRepository = candidateRepository;
    }

    public Candidate register(Candidate candidate) {
        if (candidate.getFullName() == null || candidate.getFullName().isBlank()) {
            throw new IllegalArgumentException("fullName is required");
        }
        if (candidate.getEmail() == null || candidate.getEmail().isBlank()) {
            throw new IllegalArgumentException("email is required");
        }
        if (candidate.getDistrictPreference() == null || candidate.getDistrictPreference().isBlank()) {
            throw new IllegalArgumentException("districtPreference is required");
        }
        return candidateRepository.insert(candidate);
    }

    public Candidate get(long id) {
        return candidateRepository.findById(id);
    }
}
