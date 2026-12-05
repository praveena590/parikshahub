package com.parikshahub.common.clock;

import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;

/**
 * A java.time.Clock that every service injects instead of calling
 * Instant.now()/LocalDateTime.now() directly. In production it just returns
 * the real time. In tests it can be frozen at a fixed instant and advanced
 * manually, so time-dependent logic (like scheduled result publication) can
 * be tested deterministically instead of depending on wall-clock timing.
 */
@Component
public class VirtualClock extends Clock {

    private final ZoneId zone;

    // null means "use the real system clock". Only set (via freeze) in tests.
    private volatile Instant fixedInstant;

    public VirtualClock() {
        this(ZoneId.of("UTC"), null);
    }

    private VirtualClock(ZoneId zone, Instant fixedInstant) {
        this.zone = zone;
        this.fixedInstant = fixedInstant;
    }

    @Override
    public ZoneId getZone() {
        return zone;
    }

    @Override
    public Clock withZone(ZoneId newZone) {
        return new VirtualClock(newZone, fixedInstant);
    }

    @Override
    public Instant instant() {
        Instant frozen = fixedInstant;
        return frozen != null ? frozen : Instant.now();
    }

    /** Test-only: freeze "now" at a fixed instant. */
    public void freeze(Instant instant) {
        this.fixedInstant = instant;
    }

    /** Test-only: move the frozen clock forward, e.g. to cross a result-publication time. */
    public void advanceBy(Duration duration) {
        Instant current = fixedInstant;
        if (current == null) {
            throw new IllegalStateException("Cannot advance a clock that isn't frozen - call freeze() first");
        }
        this.fixedInstant = current.plus(duration);
    }

    /** Test-only: go back to following the real system clock. */
    public void unfreeze() {
        this.fixedInstant = null;
    }
}
