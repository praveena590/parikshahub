package com.parikshahub.simulators.sms;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Fakes an SMS gateway with a realistic failure mode: 2% of messages are
 * silently dropped rather than cleanly rejected (a real provider would often
 * accept the request and then simply never deliver it). We simulate that by
 * returning a 500 - notify-service's SmsGatewayClient already treats any
 * non-2xx response as "send failed" and falls back to WhatsApp, so from its
 * point of view a drop and a clean rejection look the same, which is
 * realistic too.
 */
@RestController
public class SmsSimulatorController {

    private static final Logger log = LoggerFactory.getLogger(SmsSimulatorController.class);
    private static final double DROP_RATE = 0.02;

    private final AtomicLong totalRequests = new AtomicLong();
    private final AtomicLong droppedRequests = new AtomicLong();

    @PostMapping("/sms/send")
    public ResponseEntity<Map<String, Object>> send(@RequestBody Map<String, Object> request) {
        totalRequests.incrementAndGet();

        if (ThreadLocalRandom.current().nextDouble() < DROP_RATE) {
            droppedRequests.incrementAndGet();
            log.warn("Silently dropping SMS to candidate {}", request.get("candidateId"));
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(Map.of("status", "DROPPED"));
        }

        log.info("Sending SMS to candidate {}: {}", request.get("candidateId"), request.get("message"));
        return ResponseEntity.ok(Map.of("status", "SENT"));
    }

    @GetMapping("/sms/stats")
    public Map<String, Object> stats() {
        return Map.of(
                "totalRequests", totalRequests.get(),
                "droppedRequests", droppedRequests.get());
    }
}
