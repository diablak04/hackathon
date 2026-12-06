package com.smarthub.backend.sensors;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.List;

/**
 * Odczyty z czujnikow. ESP32 nie ma twarzy ani biletu Face ID - podpisuje sie kluczem SENSOR_KEY
 * (naglowek X-Sensor-Key, ten sam klucz w .env backendu i w secrets.h na ESP32).
 */
@RestController
@RequestMapping("/api/v1/sensors")
public class SensorController {

    public record ReadingRequest(String sensorId, String room, Double temperature, Double humidity) {
    }

    private final SensorService sensors;
    private final String key;

    public SensorController(SensorService sensors, @Value("${hub.sensors.key:}") String key) {
        this.sensors = sensors;
        this.key = key == null ? "" : key.trim();
    }

    @GetMapping
    public List<SensorService.Reading> list() {
        return sensors.all();
    }

    @PostMapping("/readings")
    public SensorService.Reading post(@RequestHeader(value = "X-Sensor-Key", required = false) String sentKey,
                                      @RequestBody ReadingRequest body) {
        if (key.isEmpty()) throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Ustaw SENSOR_KEY w .env backendu");
        if (sentKey == null || !MessageDigest.isEqual(key.getBytes(StandardCharsets.UTF_8), sentKey.trim().getBytes(StandardCharsets.UTF_8))) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Zły klucz czujnika");
        }
        String id = body == null ? null : body.sensorId();
        if (id == null || !id.matches("[A-Za-z0-9_-]{1,32}")) throw bad("sensorId: litery, cyfry, - _ (max 32)");
        String room = body.room() == null || body.room().isBlank() ? "Salon" : body.room().trim();
        if (room.length() > 40) throw bad("room: max 40 znaków");
        Double t = body.temperature();
        Double h = body.humidity();
        if (t == null && h == null) throw bad("brak temperature/humidity");
        if (t != null && (!Double.isFinite(t) || t < -40 || t > 85)) throw bad("temperature poza zakresem");
        if (h != null && (!Double.isFinite(h) || h < 0 || h > 100)) throw bad("humidity poza zakresem");
        return sensors.record(id, room, t, h);
    }

    private static ResponseStatusException bad(String msg) {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, msg);
    }
}
