package com.parikshahub.notifyservice.webhook;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.parikshahub.common.events.EventPoller;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestTemplate;

@Component
public class WebhookDeliveryEventHandler implements EventPoller.EventHandler {

    private final ObjectMapper objectMapper;
    private final WebhookDeliveryRepository deliveryRepository;
    private final WebhookSubscriptionRepository subscriptionRepository;
    private final WebhookSigner webhookSigner;
    private final RestTemplate restTemplate;

    public WebhookDeliveryEventHandler(ObjectMapper objectMapper,
                                        WebhookDeliveryRepository deliveryRepository,
                                        WebhookSubscriptionRepository subscriptionRepository,
                                        WebhookSigner webhookSigner,
                                        RestTemplate restTemplate) {
        this.objectMapper = objectMapper;
        this.deliveryRepository = deliveryRepository;
        this.subscriptionRepository = subscriptionRepository;
        this.webhookSigner = webhookSigner;
        this.restTemplate = restTemplate;
    }

    @Override
    public String getTopic() {
        return "WEBHOOK_DELIVERY_REQUESTED";
    }

    @Override
    public void handle(EventPoller.EventRecord event) throws Exception {
        JsonNode payload = objectMapper.readTree(event.payloadJson());
        long deliveryId = payload.get("deliveryId").asLong();

        WebhookDelivery delivery = deliveryRepository.findById(deliveryId)
                .orElseThrow(() -> new IllegalStateException("No delivery found for id " + deliveryId));
        if ("DELIVERED".equals(delivery.getStatus())) {
            return; // already delivered - redelivered event, nothing to do
        }

        WebhookSubscription subscription = subscriptionRepository.findById(delivery.getSubscriptionId())
                .orElseThrow(() -> new IllegalStateException("No subscription found for id " + delivery.getSubscriptionId()));

        String signature = webhookSigner.sign(delivery.getPayloadJson(), subscription.getSecret());

        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        headers.set("X-Signature", "sha256=" + signature);
        HttpEntity<String> request = new HttpEntity<>(delivery.getPayloadJson(), headers);

        // A non-2xx response or a connection failure throws out of
        // postForEntity, which EventPoller treats like any other handler
        // failure: retried with exponential backoff, then dead-lettered
        // after max_attempts. That's the "retry support" the invariant asks
        // for, entirely reused from common-lib - nothing webhook-specific.
        restTemplate.postForEntity(subscription.getUrl(), request, Void.class);

        deliveryRepository.markDelivered(deliveryId);
    }
}
