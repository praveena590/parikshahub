package com.parikshahub.simulators.webhook;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;

/**
 * Stands in for a department's own webhook endpoint, so notify-service's
 * signed-delivery-with-retry code (Slice 10) has a real HTTP endpoint to
 * call. Just logs what it received; doesn't verify the signature itself -
 * a real department's receiver would recompute the HMAC and compare.
 */
@RestController
public class WebhookReceiverController {

    private static final Logger log = LoggerFactory.getLogger(WebhookReceiverController.class);

    @PostMapping("/webhook-receiver/{department}")
    public ResponseEntity<Void> receive(@PathVariable String department,
                                         @RequestHeader(value = "X-Signature", required = false) String signature,
                                         @RequestBody String payload) {
        log.info("Received webhook for department '{}' (signature={}): {}", department, signature, payload);
        return ResponseEntity.ok().build();
    }
}
