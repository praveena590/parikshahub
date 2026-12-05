package com.parikshahub.simulators.whatsapp;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/** Always succeeds - it's the reliable fallback channel, unlike the flaky SMS simulator. */
@RestController
public class WhatsAppSimulatorController {

    private static final Logger log = LoggerFactory.getLogger(WhatsAppSimulatorController.class);

    @PostMapping("/whatsapp/send")
    public ResponseEntity<Map<String, Object>> send(@RequestBody Map<String, Object> request) {
        log.info("Sending WhatsApp message to candidate {}: {}", request.get("candidateId"), request.get("message"));
        return ResponseEntity.ok(Map.of("status", "SENT"));
    }
}
