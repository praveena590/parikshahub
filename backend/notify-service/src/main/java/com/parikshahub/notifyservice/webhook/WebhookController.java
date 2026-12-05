package com.parikshahub.notifyservice.webhook;

import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
@RequestMapping("/api/webhooks")
public class WebhookController {

    private final WebhookSubscriptionRepository subscriptionRepository;
    private final WebhookDeliveryService webhookDeliveryService;

    public WebhookController(WebhookSubscriptionRepository subscriptionRepository,
                              WebhookDeliveryService webhookDeliveryService) {
        this.subscriptionRepository = subscriptionRepository;
        this.webhookDeliveryService = webhookDeliveryService;
    }

    @PostMapping
    public Map<String, Object> register(@RequestBody RegisterWebhookRequest request) {
        long id = subscriptionRepository.insert(request.getDepartmentName(), request.getUrl(), request.getSecret());
        return Map.of("subscriptionId", id);
    }

    @PostMapping("/trigger")
    public void trigger(@RequestBody TriggerWebhookRequest request) {
        webhookDeliveryService.triggerAll(request.getEventType(), request.getPayload());
    }
}
