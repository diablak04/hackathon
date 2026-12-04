package com.smarthub.backend.smarthome;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

/**
 * Abstraction layer over smart home providers (Home Assistant, MQTT, Matter).
 * Na razie: stan urzadzen w pamieci (te same urzadzenia co w homeStore.ts frontendu), zmiany rozglaszane do klientow.
 */
@Slf4j
@Service
public class SmartHomeService {

    public record DeviceResult(String room, String deviceName, String action, String value, String status) {
    }

    private static final Locale PL = Locale.forLanguageTag("pl");

    private final Map<String, SmartDevice> devices = new LinkedHashMap<>();
    private final List<Consumer<SmartDevice>> listeners = new CopyOnWriteArrayList<>();

    public SmartHomeService() {
        add(new SmartDevice("l1", "Lampa główna", "Salon", "light", true, 75).aliases("światło", "lampa", "żyrandol"));
        add(new SmartDevice("l2", "Taśma LED TV", "Salon", "light", true, 40).aliases("taśma", "led", "podświetlenie"));
        add(new SmartDevice("tv1", "Telewizor OLED", "Salon", "tv", false, null).aliases("telewizor", "tv", "telewizję"));
        add(new SmartDevice("t1", "Termostat", "Salon", "thermostat", true, 22).aliases("ogrzewanie", "grzanie", "kaloryfer"));
        add(new SmartDevice("l3", "Lampka nocna", "Sypialnia", "light", false, 30).aliases("lampka", "światło", "lampa"));
        add(new SmartDevice("t2", "Termostat", "Sypialnia", "thermostat", true, 20).aliases("ogrzewanie", "grzanie", "kaloryfer"));
        add(new SmartDevice("d1", "Zamek główny", "Przedpokój", "lock", true, null).aliases("zamek", "drzwi"));
    }

    private void add(SmartDevice d) {
        devices.put(d.id, d);
    }

    /** Powiadomienie o zmianie stanu (np. rozeslanie do tabletow przez WebSocket). */
    public void onChange(Consumer<SmartDevice> listener) {
        listeners.add(listener);
    }

    public synchronized List<SmartDevice> devices() {
        return devices.values().stream().map(SmartDevice::copy).toList();
    }

    public synchronized Optional<SmartDevice> byId(String id) {
        return Optional.ofNullable(devices.get(id)).map(SmartDevice::copy);
    }

    /**
     * Znajduje urzadzenie po id, nazwie, aliasie i pokoju (bez wielkosci liter i polskich znakow).
     * Przy remisie wygrywa urzadzenie z podanego pokoju, potem z salonu.
     */
    public synchronized Optional<SmartDevice> find(String query, String room) {
        if (query == null || query.isBlank()) return Optional.empty();
        if (devices.containsKey(query)) return byId(query);
        String q = norm(query);
        String r = room == null ? "" : norm(room);
        return devices.values().stream()
                .filter(d -> score(d, q) > 0)
                .max(Comparator.<SmartDevice>comparingInt(d -> score(d, q))
                        .thenComparing(d -> !r.isEmpty() && (norm(d.room).startsWith(stem(r)) || q.contains(stem(norm(d.room)))))
                        .thenComparing(d -> norm(d.room).equals("salon")))
                .map(SmartDevice::copy);
    }

    private static int score(SmartDevice d, String q) {
        int best = 0;
        String name = norm(d.name);
        if (q.contains(name) || name.contains(q)) best = 100 + name.length();
        for (String a : d.aliases) {
            String an = norm(a);
            if (q.contains(stem(an)) || an.contains(q)) best = Math.max(best, 10 + an.length());
        }
        if (best > 0 && q.contains(stem(norm(d.room)))) best += 50;
        return best;
    }

    /**
     * Ustawia urzadzenie. on == null = bez zmiany wl/wyl; value == null = bez zmiany jasnosci/temperatury.
     */
    public DeviceResult apply(String deviceId, Boolean on, Integer value, String actor) {
        SmartDevice changed;
        synchronized (this) {
            SmartDevice d = devices.get(deviceId);
            if (d == null) return new DeviceResult("", deviceId, "set", null, "NOT_FOUND");
            if (on != null) d.isOn = on;
            if (value != null) {
                d.value = d.isLight() ? Math.max(1, Math.min(100, value)) : d.isHeating() ? Math.max(5, Math.min(30, value)) : value;
                if (on == null && (d.isLight() || d.isHeating())) d.isOn = true;
            }
            changed = d.copy();
        }
        log.info("SmartHome: {} -> on={}, value={} ({})", changed.name, changed.isOn, changed.value, actor);
        listeners.forEach(l -> l.accept(changed));
        // TODO: Wire Home Assistant WebSocket / REST, MQTT albo Tuya dla prawdziwych urzadzen (driver != "sim")
        return new DeviceResult(changed.room, changed.name, changed.isOn ? "turn_on" : "turn_off",
                changed.value == null ? null : String.valueOf(changed.value), "OK");
    }

    /** Zgodnosc z dotychczasowym API (narzedzie controlDevice): akcje turn_on, turn_off, set_temperature, set_brightness. */
    public DeviceResult execute(String room, String deviceName, String action, String value) {
        log.info("SmartHome command: room={}, device={}, action={}, value={}", room, deviceName, action, value);
        Optional<SmartDevice> d = find(deviceName, room);
        if (d.isEmpty()) return new DeviceResult(room, deviceName, action, value, "NOT_FOUND");
        Integer v = parseInt(value);
        String a = action == null ? "" : action.toLowerCase(PL);
        Boolean on = switch (a) {
            case "turn_on", "on", "lock", "close" -> true;
            case "turn_off", "off", "unlock", "open" -> false;
            default -> null;
        };
        return apply(d.get().id, on, v, "controlDevice");
    }

    private static Integer parseInt(String s) {
        if (s == null) return null;
        try {
            return (int) Math.round(Double.parseDouble(s.replace(',', '.').replaceAll("[^0-9.\\-]", "")));
        } catch (NumberFormatException e) {
            return null;
        }
    }

    static String norm(String s) {
        String n = Normalizer.normalize(s.toLowerCase(PL).replace('ł', 'l'), Normalizer.Form.NFD);
        return n.replaceAll("\\p{M}", "").trim();
    }

    /** "lampka" pasuje tez do "lampke", "salon" do "salonie". */
    static String stem(String w) {
        return w.length() > 4 ? w.substring(0, w.length() - 1) : w;
    }

    /** Lista do promptu modelu. */
    public String describeForPrompt() {
        List<String> lines = new ArrayList<>();
        for (SmartDevice d : devices()) {
            lines.add("- " + d.id + ": " + d.name + " (pokój: " + d.room + ", typ: " + d.type
                    + (d.adultsOnly ? ", tylko dla dorosłych" : "")
                    + ", teraz: " + (d.isOn ? ("lock".equals(d.type) ? "zamknięty" : "włączone") : ("lock".equals(d.type) ? "otwarty" : "wyłączone"))
                    + (d.value != null ? (d.isLight() ? " " + d.value + "%" : d.isHeating() ? " " + d.value + "°C" : "") : "")
                    + ")");
        }
        return String.join("\n", lines);
    }
}
