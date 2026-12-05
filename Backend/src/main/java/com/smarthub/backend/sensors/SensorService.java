package com.smarthub.backend.sensors;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Prawdziwe czujniki w domu (np. ESP32 z termometrem). Urzadzenie co kilkadziesiat sekund wysyla odczyt,
 * hub trzyma ostatni z kazdego czujnika, rozsyla go na ekrany (WS) i daje automatyzacjom "gdy temperatura...".
 */
@Service
public class SensorService {

    /** Odczyt starszy niz tyle = czujnik offline (nie pokazujemy go jako aktualnej temperatury). */
    public static final Duration STALE_AFTER = Duration.ofMinutes(5);

    public record Reading(String sensorId, String room, Double temperature, Double humidity, Instant at) {
        public boolean fresh() {
            return at.isAfter(Instant.now().minus(STALE_AFTER));
        }
    }

    public record SensorsUpdatedEvent(List<Reading> readings) {
    }

    private final Map<String, Reading> latest = new ConcurrentHashMap<>();
    private final ApplicationEventPublisher events;

    public SensorService(ApplicationEventPublisher events) {
        this.events = events;
    }

    public Reading record(String sensorId, String room, Double temperature, Double humidity) {
        Reading r = new Reading(sensorId, room, round(temperature), round(humidity), Instant.now());
        latest.put(sensorId, r);
        events.publishEvent(new SensorsUpdatedEvent(all()));
        return r;
    }

    public List<Reading> all() {
        return latest.values().stream().sorted(Comparator.comparing(Reading::room).thenComparing(Reading::sensorId)).toList();
    }

    /** Aktualna temperatura w pokoju (null = dowolny pokoj, najnowszy odczyt). */
    public Optional<Reading> temperatureIn(String room) {
        return pick(all(), room);
    }

    public static Optional<Reading> pick(List<Reading> readings, String room) {
        return readings.stream()
                .filter(Reading::fresh)
                .filter(r -> r.temperature() != null)
                .filter(r -> room == null || room.isBlank() || r.room().equalsIgnoreCase(room.trim()))
                .max(Comparator.comparing(Reading::at));
    }

    /** Linia do [Kontekst] modelu. */
    public String describe() {
        List<Reading> list = all();
        if (list.isEmpty()) return "brak czujników temperatury w domu";
        StringBuilder sb = new StringBuilder();
        for (Reading r : list) {
            if (!sb.isEmpty()) sb.append("; ");
            sb.append(r.room()).append(": ");
            if (!r.fresh()) {
                sb.append("czujnik offline");
                continue;
            }
            if (r.temperature() != null) sb.append(fmt(r.temperature())).append("°C");
            if (r.humidity() != null) sb.append(", wilgotność ").append(Math.round(r.humidity())).append("%");
        }
        return sb.toString();
    }

    public static String fmt(double t) {
        return String.format(java.util.Locale.ROOT, "%.1f", t).replace('.', ',');
    }

    private static Double round(Double v) {
        return v == null ? null : Math.round(v * 10) / 10.0;
    }
}
