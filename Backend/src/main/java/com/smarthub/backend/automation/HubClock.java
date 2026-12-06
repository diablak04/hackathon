package com.smarthub.backend.automation;

import java.time.Duration;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.temporal.ChronoUnit;
import org.springframework.stereotype.Component;

/**
 * Zegar domu. Na pokazie mozna przestawic godzine (np. na 18:59) i przyspieszyc czas,
 * zeby automatyzacja "o 19" wykonala sie na oczach jury.
 */
@Component
public class HubClock {
    private volatile LocalDateTime anchor = null;
    private volatile long anchorNanos = System.nanoTime();
    private volatile double speed = 1.0;

    public LocalDateTime now() {
        LocalDateTime a = anchor;
        if (a == null && speed == 1.0) return LocalDateTime.now().truncatedTo(ChronoUnit.SECONDS);
        LocalDateTime base = a != null ? a : LocalDateTime.now();
        long elapsed = (long) ((System.nanoTime() - anchorNanos) * speed);
        return base.plus(Duration.ofNanos(elapsed)).truncatedTo(ChronoUnit.SECONDS);
    }

    public synchronized void set(LocalTime time, Double newSpeed) {
        LocalDateTime current = now();
        anchor = time != null ? current.toLocalDate().atTime(time) : current;
        anchorNanos = System.nanoTime();
        if (newSpeed != null && newSpeed > 0) speed = newSpeed;
    }

    public synchronized void reset() {
        anchor = null;
        speed = 1.0;
        anchorNanos = System.nanoTime();
    }

    public double speed() {
        return speed;
    }

    public boolean isDemo() {
        return anchor != null || speed != 1.0;
    }
}
