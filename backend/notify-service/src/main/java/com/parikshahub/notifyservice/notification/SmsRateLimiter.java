package com.parikshahub.notifyservice.notification;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.util.concurrent.Semaphore;

/**
 * Fixed-window rate limiter: refills to CAPACITY permits once per second.
 * Simple on purpose - a true token bucket would smooth bursts out more
 * finely, but "at most 100 per second" is exactly what the refill-once-a-
 * second approach guarantees, and it's easy to read and reason about.
 */
@Component
public class SmsRateLimiter {

    private static final int PERMITS_PER_SECOND = 100;

    private final Semaphore permits = new Semaphore(PERMITS_PER_SECOND);

    /** Blocks the caller until a send slot is available. */
    public void acquire() throws InterruptedException {
        permits.acquire();
    }

    @Scheduled(fixedRate = 1000)
    public void refill() {
        // Reset to full capacity every second rather than letting unused
        // permits roll over - that keeps this "at most 100 per second", not
        // an average that could let a burst spend several seconds' worth at once.
        permits.drainPermits();
        permits.release(PERMITS_PER_SECOND);
    }
}
