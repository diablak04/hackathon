package com.smarthub.backend.ws;

import com.smarthub.backend.automation.AutomationService;
import com.smarthub.backend.automation.HubClock;
import com.smarthub.backend.smarthome.SmartHomeService;
import jakarta.annotation.PostConstruct;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/**
 * Rozsyla zmiany do wszystkich podlaczonych tabletow (UI_CARD):
 * DEVICE_STATE (jedno urzadzenie), DEVICES (wszystkie), AUTOMATIONS (lista), AUTOMATION_FIRED, CLOCK.
 */
@Component
@RequiredArgsConstructor
public class HubBroadcaster {
    private final SmartHomeService smartHome;
    private final AutomationService automations;
    private final HubClock clock;
    private final Set<ClientSession> sessions = ConcurrentHashMap.newKeySet();

    @PostConstruct
    void wire() {
        smartHome.onChange(d -> sessions.forEach(s -> s.sendUiCard("DEVICE_STATE", d)));
        automations.onChange(() -> sessions.forEach(s -> s.sendUiCard("AUTOMATIONS", automations.list())));
        automations.onFired(a -> sessions.forEach(s -> s.sendUiCard("AUTOMATION_FIRED", a)));
    }

    public void register(ClientSession s) {
        sessions.add(s);
        // Stan poczatkowy, zeby tablet nie musial pytac REST-em.
        s.sendUiCard("DEVICES", smartHome.devices());
        s.sendUiCard("AUTOMATIONS", automations.list());
        s.sendUiCard("CLOCK", clockInfo());
    }

    public void unregister(ClientSession s) {
        sessions.remove(s);
    }

    public void clockChanged() {
        sessions.forEach(s -> s.sendUiCard("CLOCK", clockInfo()));
    }

    public Map<String, Object> clockInfo() {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("now", clock.now().toString());
        m.put("speed", clock.speed());
        m.put("demo", clock.isDemo());
        return m;
    }
}
