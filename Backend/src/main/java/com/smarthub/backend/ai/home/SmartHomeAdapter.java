package com.smarthub.backend.ai.home;

import com.smarthub.backend.smarthome.SmartHomeService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;

/**
 * Most miedzy AI a {@link SmartHomeService}: AI (narzedzia, automatyzacje, parser zapasowy) widzi urzadzenia
 * z aliasami po polsku, a kazda zmiana idzie przez SmartHomeService - wiec frontend dostaje DEVICE_UPDATED po WS.
 */
@Slf4j
@Component
public class SmartHomeAdapter implements HomePort {

    /** Inne nazwy, po ktorych domownik wola urzadzenie (do parsera zapasowego i promptu). */
    private static final Map<String, List<String>> ALIASES = Map.of(
            "l1", List.of("światło", "lampa", "żyrandol"),
            "l2", List.of("taśma", "led", "podświetlenie"),
            "tv1", List.of("telewizor", "tv", "telewizję"),
            "t1", List.of("ogrzewanie", "grzanie", "kaloryfer"),
            "l3", List.of("lampka", "światło", "lampa"),
            "t2", List.of("ogrzewanie", "grzanie", "kaloryfer"),
            "d1", List.of("zamek", "drzwi"));

    /** Stan startowy (do "Reset demo"): id -> {isOn, value}. */
    private static final Map<String, Object[]> DEMO_STATE = Map.of(
            "l1", new Object[]{true, 75}, "l2", new Object[]{true, 40}, "tv1", new Object[]{false, null},
            "t1", new Object[]{true, 22}, "l3", new Object[]{false, 30}, "t2", new Object[]{true, 20},
            "d1", new Object[]{true, null});

    private final SmartHomeService smartHome;
    private final List<Consumer<SmartDevice>> listeners = new CopyOnWriteArrayList<>();
    private final List<String> history = new CopyOnWriteArrayList<>();

    public SmartHomeAdapter(SmartHomeService smartHome) {
        this.smartHome = smartHome;
    }

    @Override
    public List<SmartDevice> devices() {
        return smartHome.getAllDevices().stream().map(SmartHomeAdapter::convert).toList();
    }

    @Override
    public Optional<SmartDevice> byId(String id) {
        return smartHome.getAllDevices().stream().filter(d -> d.id().equals(id)).findFirst().map(SmartHomeAdapter::convert);
    }

    @Override
    public synchronized SmartDevice apply(String deviceId, Boolean on, Integer value, String actor) {
        SmartDevice d = byId(deviceId).orElseThrow(() -> new IllegalArgumentException("Nieznane urządzenie: " + deviceId));
        if (value != null) {
            int v = d.isLight() ? Math.max(1, Math.min(100, value)) : d.isHeating() ? Math.max(5, Math.min(30, value)) : value;
            smartHome.setDeviceValue(deviceId, v);
            if (on == null && (d.isLight() || d.isHeating()) && !d.isOn) smartHome.toggleDevice(deviceId, true);
        }
        if (on != null) smartHome.toggleDevice(deviceId, on);
        SmartDevice changed = byId(deviceId).orElseThrow();
        String line = changed.name + " (" + changed.room + "): " + HomeDescriber.state(changed) + " ← " + actor;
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

    /** Przywraca stan startowy urzadzen (przycisk "Reset demo"). */
    public synchronized void resetDemo() {
        DEMO_STATE.forEach((id, s) -> {
            if (s[1] != null) smartHome.setDeviceValue(id, (Integer) s[1]);
            smartHome.toggleDevice(id, (Boolean) s[0]);
        });
        history.clear();
    }

    private static SmartDevice convert(SmartHomeService.SmartDevice d) {
        SmartDevice x = new SmartDevice(d.id(), d.name(), d.room(), d.type(), d.isOn(), d.value());
        x.aliases.addAll(ALIASES.getOrDefault(d.id(), List.of()));
        return x;
    }
}
