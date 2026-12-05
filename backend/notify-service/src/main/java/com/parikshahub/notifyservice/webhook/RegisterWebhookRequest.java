package com.parikshahub.notifyservice.webhook;

/** Request body for POST /api/webhooks. */
public class RegisterWebhookRequest {

    private String departmentName;
    private String url;
    private String secret;

    public String getDepartmentName() {
        return departmentName;
    }

    public void setDepartmentName(String departmentName) {
        this.departmentName = departmentName;
    }

    public String getUrl() {
        return url;
    }

    public void setUrl(String url) {
        this.url = url;
    }

    public String getSecret() {
        return secret;
    }

    public void setSecret(String secret) {
        this.secret = secret;
    }
}
