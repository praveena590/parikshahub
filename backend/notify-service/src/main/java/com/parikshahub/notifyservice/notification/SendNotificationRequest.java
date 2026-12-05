package com.parikshahub.notifyservice.notification;

/** Request body for POST /api/notifications. */
public class SendNotificationRequest {

    private long candidateId;
    private String message;

    public long getCandidateId() {
        return candidateId;
    }

    public void setCandidateId(long candidateId) {
        this.candidateId = candidateId;
    }

    public String getMessage() {
        return message;
    }

    public void setMessage(String message) {
        this.message = message;
    }
}
