package com.parikshahub.notifyservice.notification;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestTemplate;

import java.util.Map;

@Component
public class SmsGatewayClient {

    private static final Logger log = LoggerFactory.getLogger(SmsGatewayClient.class);

    private final RestTemplate restTemplate;
    private final String gatewayUrl;
    private final SmsRateLimiter rateLimiter;

    public SmsGatewayClient(RestTemplate restTemplate,
                             @Value("${sms.gateway-url}") String gatewayUrl,
                             SmsRateLimiter rateLimiter) {
        this.restTemplate = restTemplate;
        this.gatewayUrl = gatewayUrl;
        this.rateLimiter = rateLimiter;
    }

    /** Returns true if the gateway accepted the message; false if it rejected or silently dropped it. */
    public boolean send(long candidateId, String message) {
        try {
            rateLimiter.acquire();
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            return false;
        }

        try {
            restTemplate.postForEntity(gatewayUrl, Map.of("candidateId", candidateId, "message", message), Void.class);
            return true;
        } catch (RestClientException ex) {
            // Gateway returned an error, or - per the simulator's 2%
            // silent-drop behaviour - the request simply never succeeded.
            log.warn("SMS gateway send failed for candidate {}: {}", candidateId, ex.getMessage());
            return false;
        }
    }
}
