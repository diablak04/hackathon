package com.smarthub.backend.music;

import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

@Slf4j
@Service
public class RadioService {

    public record RadioUpdatedEvent(RadioState state) {
    }

    private record RbStation(
            String stationuuid,
            String name,
            String url_resolved,
            String codec,
            int bitrate,
            String tags
    ) {
    }

    private record CachedStations(List<RadioStation> stations, Instant expiresAt) {
    }

    private final RestClient restClient;
    private final ApplicationEventPublisher eventPublisher;
    private final Map<String, CachedStations> cache = new ConcurrentHashMap<>();
    private final Map<String, RadioStation> stationIndex = new ConcurrentHashMap<>();

    private volatile boolean playing = false;
    private volatile String activeMood = "lofi";
    private volatile RadioStation currentStation;
    private volatile int volume = 70;

    public RadioService(RestClient.Builder restClientBuilder, ApplicationEventPublisher eventPublisher) {
        this.restClient = restClientBuilder
                .baseUrl("https://de1.api.radio-browser.info")
                .defaultHeader("User-Agent", "HomeDockOS/1.0")
                .build();
        this.eventPublisher = eventPublisher;
        List<RadioStation> initial = curatedStations();
        initial.forEach(s -> stationIndex.put(s.id(), s));
        this.currentStation = initial.getFirst();
    }

    private List<RadioStation> curatedStations() {
        return List.of(
                new RadioStation("cur-lofi-1", "Nightwave Plaza", "lofi", "Comfy Lo-Fi",
                        "http://radio.plaza.one/mp3", "MP3", 128, "lofi, chillwave, comfy", "Curated"),
                new RadioStation("cur-lofi-2", "Lofi 24/7 Chill", "lofi", "Comfy Lo-Fi",
                        "http://usa9.fastcast4u.com/proxy/jamz?mp=/1", "MP3", 128, "chillout, lofi", "Curated"),
                new RadioStation("cur-morning-1", "Smooth Chill", "morning", "Zimny poranek",
                        "https://media-ssl.musicradio.com/ChillMP3", "MP3", 128, "chillout, mellow, warm", "Global Radio"),
                new RadioStation("cur-morning-2", "Capital FM London", "morning", "Zimny poranek",
                        "http://media-ice.musicradio.com/CapitalMP3", "MP3", 128, "pop, hits, energetic, good mood", "Global Radio"),
                new RadioStation("cur-morning-3", "Antenne Bayern Chillout", "morning", "Zimny poranek",
                        "http://mp3channels.webradio.antenne.de/chillout", "MP3", 128, "chillout, lounge, easy", "Antenne Bayern"),
                new RadioStation("cur-rainy-1", "Ambient Sleeping Pill", "rainy", "Deszczowy wieczór",
                        "http://radio.stereoscenic.com/asp-h", "MP3", 128, "ambient, sleep, calm", "Stereoscenic"),
                new RadioStation("cur-rainy-2", "Nature Radio Rain", "rainy", "Deszczowy wieczór",
                        "https://maggie.torontocast.com:2020/stream/natureradiorain", "MP3", 128, "rain sounds, nature, sleep, relax", "Nature Radio"),
                new RadioStation("cur-rainy-3", "Piano for Sleep", "rainy", "Deszczowy wieczór",
                        "http://air.radioart.com/fPiano_for_sleep.mp3", "MP3", 128, "piano, sleep, quiet", "Radio Art"),
                new RadioStation("cur-rainy-4", "101 Smooth Jazz", "rainy", "Deszczowy wieczór",
                        "http://jking.cdnstream1.com/b22139_128mp3", "MP3", 128, "jazz, smooth, evening, dinner", "101 Smooth Jazz"),
                new RadioStation("cur-xmas-1", "1000 Christmashits", "christmas", "Grudzień i Święta",
                        "http://1000christmashits.stream.laut.fm/1000christmashits", "MP3", 128, "christmas, hits, festive", "laut.fm"),
                new RadioStation("cur-xmas-2", "Antenne Bayern Weihnachtshits", "christmas", "Grudzień i Święta",
                        "http://mp3channels.webradio.antenne.de/weihnachts-hits", "MP3", 128, "christmas, pop, festive", "Antenne Bayern"),
                new RadioStation("cur-xmas-3", "Christmas Radio", "christmas", "Grudzień i Święta",
                        "http://xmasfm1.dmd2streaming.com/christmasradiofm-128.mp3", "MP3", 128, "christmas, classics, carols", "Christmas Radio")
        );
    }

    /** Stacje z aplikacji (te same, co w zakladce Muzyka) - z tej listy wybiera AI. */
    public List<RadioStation> catalog() {
        return curatedStations();
    }

    public List<RadioStation> getStations(String mood) {
        String normalizedMood = (mood == null || mood.isBlank()) ? "all" : mood.toLowerCase();
        if ("all".equals(normalizedMood)) {
            List<RadioStation> all = new ArrayList<>(curatedStations());
            all.addAll(fetchFromRadioBrowser("lofi", "Comfy Lo-Fi"));
            return deduplicate(all);
        }

        List<RadioStation> curatedForMood = curatedStations().stream()
                .filter(s -> s.mood().equalsIgnoreCase(normalizedMood))
                .toList();

        String rbTag = switch (normalizedMood) {
            case "morning" -> "chillout";
            case "rainy" -> "ambient";
            case "christmas" -> "christmas";
            default -> "lofi";
        };
        String moodLabel = switch (normalizedMood) {
            case "morning" -> "Zimny poranek";
            case "rainy" -> "Deszczowy wieczór";
            case "christmas" -> "Grudzień i Święta";
            default -> "Comfy Lo-Fi";
        };

        List<RadioStation> combined = new ArrayList<>(curatedForMood);
        combined.addAll(fetchFromRadioBrowser(rbTag, moodLabel));
        return deduplicate(combined);
    }

    private List<RadioStation> fetchFromRadioBrowser(String tag, String moodLabel) {
        CachedStations cached = cache.get(tag);
        if (cached != null && cached.expiresAt().isAfter(Instant.now())) {
            return cached.stations();
        }
        try {
            RbStation[] raw = restClient.get()
                    .uri("/json/stations/bytag/{tag}?limit=8&hidebroken=true&order=votes&reverse=true", tag)
                    .retrieve()
                    .body(RbStation[].class);

            List<RadioStation> parsed = new ArrayList<>();
            if (raw != null) {
                for (RbStation rb : raw) {
                    if (rb.url_resolved() == null || rb.url_resolved().isBlank()) continue;
                    String codec = rb.codec() == null ? "MP3" : rb.codec().toUpperCase();
                    if (!codec.contains("MP3") && !codec.contains("AAC")) continue;
                    String id = "rb-" + rb.stationuuid();
                    RadioStation st = new RadioStation(
                            id,
                            rb.name().trim(),
                            tag,
                            moodLabel,
                            rb.url_resolved().trim(),
                            codec,
                            rb.bitrate() > 0 ? rb.bitrate() : 128,
                            rb.tags() == null ? tag : rb.tags(),
                            "RadioBrowser"
                    );
                    parsed.add(st);
                    stationIndex.put(id, st);
                }
            }
            cache.put(tag, new CachedStations(parsed, Instant.now().plusSeconds(600)));
            return parsed;
        } catch (Exception e) {
            log.warn("Nie udalo sie pobrac stacji RadioBrowser dla tagu {}: {}", tag, e.getMessage());
            return List.of();
        }
    }

    private List<RadioStation> deduplicate(List<RadioStation> input) {
        Map<String, RadioStation> unique = new LinkedHashMap<>();
        for (RadioStation st : input) {
            unique.putIfAbsent(st.streamUrl(), st);
            stationIndex.put(st.id(), st);
        }
        return new ArrayList<>(unique.values());
    }

    public RadioState getState() {
        return new RadioState(playing, activeMood, currentStation, volume);
    }

    public RadioState play(String stationId, String mood, String name, String streamUrl) {
        RadioStation target = null;
        if (stationId != null && stationIndex.containsKey(stationId)) {
            target = stationIndex.get(stationId);
        } else if (streamUrl != null && !streamUrl.isBlank()) {
            target = new RadioStation(
                    stationId != null ? stationId : "custom-" + System.currentTimeMillis(),
                    name != null ? name : "Radio",
                    mood != null ? mood : "lofi",
                    "Własne radio",
                    streamUrl,
                    "MP3",
                    128,
                    "",
                    "Custom"
            );
            stationIndex.put(target.id(), target);
        }

        if (target == null) {
            List<RadioStation> fallback = getStations(mood != null ? mood : "lofi");
            if (!fallback.isEmpty()) target = fallback.getFirst();
        }

        if (target != null) {
            this.currentStation = target;
            this.activeMood = target.mood();
        }
        this.playing = true;
        RadioState state = getState();
        eventPublisher.publishEvent(new RadioUpdatedEvent(state));
        return state;
    }

    public RadioState playByMood(String mood) {
        List<RadioStation> list = getStations(mood);
        if (!list.isEmpty()) {
            return play(list.getFirst().id(), mood, null, null);
        }
        return play(null, mood, null, null);
    }

    public RadioState stop() {
        this.playing = false;
        RadioState state = getState();
        eventPublisher.publishEvent(new RadioUpdatedEvent(state));
        return state;
    }

    public RadioState setVolume(int nextVolume) {
        this.volume = Math.max(0, Math.min(100, nextVolume));
        RadioState state = getState();
        eventPublisher.publishEvent(new RadioUpdatedEvent(state));
        return state;
    }
}
