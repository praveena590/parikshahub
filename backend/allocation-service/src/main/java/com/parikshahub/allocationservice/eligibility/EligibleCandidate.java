package com.parikshahub.allocationservice.eligibility;

import java.time.Instant;

/** Plain data holder for one row in alloc.eligible_candidates. */
public class EligibleCandidate {

    private Long id;
    private long candidateId;
    private String districtPreference;
    private boolean requiresAccessibility;
    private Instant paymentConfirmedAt;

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

    public String getDistrictPreference() {
        return districtPreference;
    }

    public void setDistrictPreference(String districtPreference) {
        this.districtPreference = districtPreference;
    }

    public boolean isRequiresAccessibility() {
        return requiresAccessibility;
    }

    public void setRequiresAccessibility(boolean requiresAccessibility) {
        this.requiresAccessibility = requiresAccessibility;
    }

    public Instant getPaymentConfirmedAt() {
        return paymentConfirmedAt;
    }

    public void setPaymentConfirmedAt(Instant paymentConfirmedAt) {
        this.paymentConfirmedAt = paymentConfirmedAt;
    }
}
