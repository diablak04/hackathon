package com.smarthub.ai.home;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/** Dom w pamieci - te same urzadzenia (id, nazwy, pokoje) co homeStore.ts we frontendzie. */
@Component
public class SimulatedHome implements HomePort {
    private static final Logger log = LoggerFactory.getLogger(SimulatedHome.class);

    private final Map<String, SmartDevice> devices = new LinkedHashMap<>();
    private final List<Consumer<SmartDevice>> listeners = new CopyOnWriteArrayList<>();
    /** Ostatnie zmiany - do podgladu na stronie testowej. */
    private final List<String> history = new CopyOnWriteArrayList<>();

    public SimulatedHome() {
        reset();
    }

    public synchronized void reset() {
        devices.clear();
        add(new SmartDevice("l1", "Lampa główna", "Salon", "light", true, 75).aliases("światło", "lampa", "żyrandol"));
        add(new SmartDevice("l2", "Taśma LED TV", "Salon", "light", true, 40).aliases("taśma", "led", "podświetlenie"));
        add(new SmartDevice("tv1", "Telewizor OLED", "Salon", "tv", false, null).aliases("telewizor", "tv", "telewizję"));
        add(new SmartDevice("t1", "Termostat", "Salon", "thermostat", true, 22).aliases("ogrzewanie", "grzanie", "kaloryfer"));
        add(new SmartDevice("l3", "Lampka nocna", "Sypialnia", "light", false, 30).aliases("lampka", "światło", "lampa"));
        add(new SmartDevice("t2", "Termostat", "Sypialnia", "thermostat", true, 20).aliases("ogrzewanie", "grzanie", "kaloryfer"));
        add(new SmartDevice("d1", "Zamek główny", "Przedpokój", "lock", true, null).aliases("zamek", "drzwi"));
        history.clear();
    }

    private void add(SmartDevice d) {
        devices.put(d.id, d);
    }

    @Override
    public synchronized List<SmartDevice> devices() {
        return devices.values().stream().map(SmartDevice::copy).toList();
    }

    @Override
    public synchronized Optional<SmartDevice> byId(String id) {
        return Optional.ofNullable(devices.get(id)).map(SmartDevice::copy);
    }

    @Override
    public SmartDevice apply(String deviceId, Boolean on, Integer value, String actor) {
        SmartDevice changed;
        synchronized (this) {
            SmartDevice d = devices.get(deviceId);
            if (d == null) throw new IllegalArgumentException("Nieznane urządzenie: " + deviceId);
            if (on != null) d.isOn = on;
            if (value != null) {
                d.value = d.isLight() ? Math.max(1, Math.min(100, value))
                        : d.isHeating() ? Math.max(5, Math.min(30, value)) : value;
                if (on == null && (d.isLight() || d.isHeating())) d.isOn = true;
            }
            changed = d.copy();
        }
        String line = changed.name + " (" + changed.room + "): " + state(changed) + " ← " + actor;
        log.info("Dom: {}", line);
        history.add(0, line);
        while (history.size() > 30) history.remove(history.size() - 1);
        listeners.forEach(l -> l.accept(changed));
        return changed;
    }

    @Override
    public void onChange(Consumer<SmartDevice> listener) {
        listeners.add(listener);
    }

    public List<String> history() {
        return new ArrayList<>(history);
    }

    static String state(SmartDevice d) {
        if ("lock".equals(d.type)) return d.isOn ? "zamknięty" : "otwarty";
        String s = d.isOn ? "włączone" : "wyłączone";
        if (d.isOn && d.value != null) s += d.isLight() ? " " + d.value + "%" : d.isHeating() ? " " + d.value + "°C" : "";
        return s;
    }

    /** Lista urzadzen do promptu modelu. */
    public static String describe(List<SmartDevice> list) {
        List<String> lines = new ArrayList<>();
        for (SmartDevice d : list) {
            lines.add("- " + d.id + ": " + d.name + " (pokój: " + d.room + ", typ: " + d.type
                    + (d.adultsOnly ? ", tylko dla dorosłych" : "") + ", teraz: " + state(d) + ")");
        }
        return String.join("\n", lines);
    }
}
