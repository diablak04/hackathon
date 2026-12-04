package pl.hackathon.hub.home;

import java.time.Duration;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.temporal.ChronoUnit;
import org.springframework.stereotype.Component;

/**
 * Zegar domu. Na demo mozna przestawic godzine (np. na 18:59) i przyspieszyc czas,
 * zeby jury zobaczylo wykonanie reguly bez czekania do 19:00.
 */
@Component
public class DemoClock {
    private LocalDateTime anchorHome = LocalDateTime.now();
    private long anchorRealNanos = System.nanoTime();
    private double speed = 1.0;

    public synchronized LocalDateTime now() {
        long elapsed = System.nanoTime() - anchorRealNanos;
        long scaled = (long) (elapsed * speed);
        return anchorHome.plusNanos(scaled).truncatedTo(ChronoUnit.SECONDS);
    }

    public synchronized double speed() {
        return speed;
    }

    /** Ustawia godzine domu (dzisiejsza data) i/lub tempo. Null = bez zmian. */
    public synchronized void set(LocalTime time, Double newSpeed) {
        LocalDateTime current = now();
        anchorHome = time != null ? current.toLocalDate().atTime(time) : current;
        anchorRealNanos = System.nanoTime();
        if (newSpeed != null && newSpeed > 0) speed = newSpeed;
    }

    /** Powrot do prawdziwego czasu. */
    public synchronized void reset() {
        anchorHome = LocalDateTime.now();
        anchorRealNanos = System.nanoTime();
        speed = 1.0;
    }

    public boolean isReal() {
        return speed == 1.0 && Duration.between(now(), LocalDateTime.now()).abs().getSeconds() < 2;
    }
}
