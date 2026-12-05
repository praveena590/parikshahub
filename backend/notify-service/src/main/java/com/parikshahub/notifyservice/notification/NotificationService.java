package com.parikshahub.notifyservice.notification;

import org.springframework.stereotype.Service;

import java.util.Optional;

@Service
public class NotificationService {

    private final NotificationRepository notificationRepository;
    private final SmsGatewayClient smsGatewayClient;
    private final WhatsAppGatewayClient whatsAppGatewayClient;

    public NotificationService(NotificationRepository notificationRepository,
                                SmsGatewayClient smsGatewayClient,
                                WhatsAppGatewayClient whatsAppGatewayClient) {
        this.notificationRepository = notificationRepository;
        this.smsGatewayClient = smsGatewayClient;
        this.whatsAppGatewayClient = whatsAppGatewayClient;
    }

    /**
     * Deliberately NOT @Transactional: this method makes outbound HTTP calls
     * to the SMS/WhatsApp gateways, and a database transaction should never
     * be held open across network I/O (it ties up a connection for however
     * long the gateway takes to respond, and a slow gateway would then stall
     * other requests waiting on the connection pool). Each repository call
     * below commits on its own.
     */
    public Notification send(long candidateId, String message, String idempotencyKey) {
        if (idempotencyKey == null || idempotencyKey.isBlank()) {
            throw new IllegalArgumentException("Idempotency-Key header is required");
        }

        Optional<Notification> existing = notificationRepository.findByIdempotencyKey(idempotencyKey);
        if (existing.isPresent()) {
            return existing.get();
        }

        Optional<Long> insertedId = notificationRepository.insertIfAbsent(candidateId, "SMS", message, idempotencyKey);
        if (insertedId.isEmpty()) {
            // Lost a race with a concurrent request using the same key.
            return notificationRepository.findByIdempotencyKey(idempotencyKey)
                    .orElseThrow(() -> new IllegalStateException("Notification insert conflicted but no row was found"));
        }
        long id = insertedId.get();

        boolean smsSent = smsGatewayClient.send(candidateId, message);
        if (smsSent) {
            notificationRepository.markSent(id, "SMS");
        } else {
            // SMS gateway rejected or silently dropped the message (see the
            // simulator's 2% drop behaviour) - fall back to WhatsApp rather
            // than leaving the candidate unnotified.
            boolean whatsAppSent = whatsAppGatewayClient.send(candidateId, message);
            if (whatsAppSent) {
                notificationRepository.markSent(id, "WHATSAPP");
            } else {
                notificationRepository.markFailed(id);
            }
        }

        return notificationRepository.findByIdempotencyKey(idempotencyKey)
                .orElseThrow(() -> new IllegalStateException("Notification vanished after being inserted"));
    }
}
