package com.parikshahub.applicationservice.payment;

/** Plain data holder for one row in app.payments. */
public class Payment {

    private Long id;
    private Long candidateId;
    private String idempotencyKey;
    private int amountPaise;
    private String status;

    // true only when this request actually inserted a new row; false when an
    // existing payment (from a prior attempt with the same key) was returned
    // instead. Not persisted - it only tells the controller which HTTP status
    // to send back (201 vs 200).
    private boolean newlyCreated;

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public Long getCandidateId() {
        return candidateId;
    }

    public void setCandidateId(Long candidateId) {
        this.candidateId = candidateId;
    }

    public String getIdempotencyKey() {
        return idempotencyKey;
    }

    public void setIdempotencyKey(String idempotencyKey) {
        this.idempotencyKey = idempotencyKey;
    }

    public int getAmountPaise() {
        return amountPaise;
    }

    public void setAmountPaise(int amountPaise) {
        this.amountPaise = amountPaise;
    }

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }

    public boolean isNewlyCreated() {
        return newlyCreated;
    }

    public void setNewlyCreated(boolean newlyCreated) {
        this.newlyCreated = newlyCreated;
    }
}
