package com.parikshahub.notifyservice.webhook;

/** Request body for POST /api/webhooks/trigger - lets you fire a test event to every registered subscription. */
public class TriggerWebhookRequest {

    private String eventType;
    private Object payload;

    public String getEventType() {
        return eventType;
    }

    public void setEventType(String eventType) {
        this.eventType = eventType;
    }

    public Object getPayload() {
        return payload;
    }

    public void setPayload(Object payload) {
        this.payload = payload;
    }
}
