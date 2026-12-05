package com.smarthub.backend.weather;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.Instant;
import java.util.Locale;

/**
 * Pogoda na zewnatrz pod zegarem (Open-Meteo: bez klucza, wysylamy tylko wspolrzedne domu z konfiguracji).
 * Pamietamy wynik 10 minut; bez internetu zwracamy ostatni znany odczyt albo "brak danych".
 */
@RestController
@RequestMapping("/api/v1/weather")
public class WeatherController {

    private static final Logger log = LoggerFactory.getLogger(WeatherController.class);
    private static final Duration CACHE = Duration.ofMinutes(10);

    public record Weather(boolean available, String place, Double outdoorTemp, String condition, String icon, String at) {
    }

    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();
    private final ObjectMapper json;
    private final double lat;
    private final double lon;
    private final String place;
    private Weather last;
    private Instant lastAt = Instant.EPOCH;
    /** Po bledzie nie probujemy przez 2 minuty (AI pyta przy kazdym poleceniu - bez internetu nie moze czekac). */
    private Instant failedAt = Instant.EPOCH;

    public WeatherController(ObjectMapper json,
                             @Value("${hub.weather.lat:52.2297}") double lat,
                             @Value("${hub.weather.lon:21.0122}") double lon,
                             @Value("${hub.weather.place:Warszawa}") String place) {
        this.json = json;
        this.lat = lat;
        this.lon = lon;
        this.place = place;
    }

    @GetMapping
    public synchronized Weather current() {
        if (last != null && Instant.now().isBefore(lastAt.plus(CACHE))) return last;
        if (Instant.now().isBefore(failedAt.plus(Duration.ofMinutes(2)))) {
            return last != null ? last : new Weather(false, place, null, "Brak danych o pogodzie", "cloud", null);
        }
        try {
            String url = String.format(Locale.ROOT,
                    "https://api.open-meteo.com/v1/forecast?latitude=%.4f&longitude=%.4f&current=temperature_2m,weather_code,is_day&timezone=auto",
                    lat, lon);
            HttpResponse<String> res = http.send(HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofSeconds(4)).GET().build(),
                    HttpResponse.BodyHandlers.ofString());
            if (res.statusCode() != 200) throw new IllegalStateException("HTTP " + res.statusCode());
            JsonNode cur = json.readTree(res.body()).path("current");
            int code = cur.path("weather_code").asInt(-1);
            boolean day = cur.path("is_day").asInt(1) == 1;
            double t = Math.round(cur.path("temperature_2m").asDouble() * 10) / 10.0;
            last = new Weather(true, place, t, describe(code), icon(code, day), Instant.now().toString());
            lastAt = Instant.now();
        } catch (Exception e) {
            log.debug("Pogoda niedostepna: {}", e.getMessage());
            failedAt = Instant.now();
            if (last == null) return new Weather(false, place, null, "Brak danych o pogodzie", "cloud", null);
        }
        return last;
    }

    /** Kody WMO -> opis po polsku. */
    static String describe(int code) {
        if (code == 0) return "Bezchmurnie";
        if (code == 1) return "Przeważnie słonecznie";
        if (code == 2) return "Lekkie zachmurzenie";
        if (code == 3) return "Pochmurno";
        if (code == 45 || code == 48) return "Mgła";
        if (code >= 51 && code <= 57) return "Mżawka";
        if (code >= 61 && code <= 67) return "Deszcz";
        if (code >= 71 && code <= 77) return "Śnieg";
        if (code >= 80 && code <= 82) return "Przelotny deszcz";
        if (code == 85 || code == 86) return "Przelotny śnieg";
        if (code >= 95) return "Burza";
        return "Zmienne zachmurzenie";
    }

    /** Nazwa ikony dla frontu (lucide): sun, moon, cloud-sun, cloud, fog, rain, snow, storm. */
    static String icon(int code, boolean day) {
        if (code == 0 || code == 1) return day ? "sun" : "moon";
        if (code == 2) return day ? "cloud-sun" : "cloud";
        if (code == 45 || code == 48) return "fog";
        if ((code >= 51 && code <= 67) || (code >= 80 && code <= 82)) return "rain";
        if ((code >= 71 && code <= 77) || code == 85 || code == 86) return "snow";
        if (code >= 95) return "storm";
        return "cloud";
    }
}
