package com.parikshahub.notifyservice.notification;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestTemplate;

import java.util.Map;

/** No rate limiter here - the invariant only caps SMS at 100/sec; WhatsApp is the fallback channel. */
@Component
public class WhatsAppGatewayClient {

    private static final Logger log = LoggerFactory.getLogger(WhatsAppGatewayClient.class);

    private final RestTemplate restTemplate;
    private final String gatewayUrl;

    public WhatsAppGatewayClient(RestTemplate restTemplate, @Value("${whatsapp.gateway-url}") String gatewayUrl) {
        this.restTemplate = restTemplate;
        this.gatewayUrl = gatewayUrl;
    }

    public boolean send(long candidateId, String message) {
        try {
            restTemplate.postForEntity(gatewayUrl, Map.of("candidateId", candidateId, "message", message), Void.class);
            return true;
        } catch (RestClientException ex) {
            log.warn("WhatsApp gateway send failed for candidate {}: {}", candidateId, ex.getMessage());
            return false;
        }
    }
}
