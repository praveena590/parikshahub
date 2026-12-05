package com.parikshahub.notifyservice.webhook;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.parikshahub.common.events.EventPublisher;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Map;

@Service
public class WebhookDeliveryService {

    private final WebhookSubscriptionRepository subscriptionRepository;
    private final WebhookDeliveryRepository deliveryRepository;
    private final EventPublisher eventPublisher;
    private final ObjectMapper objectMapper;

    public WebhookDeliveryService(WebhookSubscriptionRepository subscriptionRepository,
                                   WebhookDeliveryRepository deliveryRepository,
                                   EventPublisher eventPublisher,
                                   ObjectMapper objectMapper) {
        this.subscriptionRepository = subscriptionRepository;
        this.deliveryRepository = deliveryRepository;
        this.eventPublisher = eventPublisher;
        this.objectMapper = objectMapper;
    }

    /** Queues one delivery per registered department subscription. */
    public void triggerAll(String eventType, Object payload) {
        String payloadJson;
        try {
            payloadJson = objectMapper.writeValueAsString(payload);
        } catch (Exception ex) {
            throw new IllegalStateException("Could not serialize webhook payload", ex);
        }

        List<WebhookSubscription> subscriptions = subscriptionRepository.findAll();
        for (WebhookSubscription subscription : subscriptions) {
            long deliveryId = deliveryRepository.insert(subscription.getId(), eventType, payloadJson);

            // The actual signing + HTTP POST happens in
            // WebhookDeliveryEventHandler, driven by the same broker.events
            // queue every other service uses. A failing department endpoint
            // gets retried with exponential backoff and eventually
            // dead-lettered by EventPoller - no bespoke webhook-retry code
            // needed here at all.
            eventPublisher.publish("notify-service", "WEBHOOK_DELIVERY_REQUESTED", Map.of("deliveryId", deliveryId));
        }
    }
}
