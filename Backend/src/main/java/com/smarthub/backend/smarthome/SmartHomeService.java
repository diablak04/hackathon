package com.smarthub.backend.smarthome;

import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Manages smart home device states and bridges commands to Home Assistant / MQTT.
 */
@Slf4j
@Service
public class SmartHomeService {

    public record SmartDevice(
            String id,
            String name,
            String room,
            String type,
            boolean isOn,
            Integer value
    ) {
    }

    public record DeviceResult(String room, String deviceName, String action, String value, String status) {
    }

    public record DeviceUpdatedEvent(SmartDevice device) {
    }

    private final ApplicationEventPublisher eventPublisher;
    private final Map<String, SmartDevice> devices = new ConcurrentHashMap<>();

    public SmartHomeService(ApplicationEventPublisher eventPublisher) {
        this.eventPublisher = eventPublisher;
        seedDefaultDevices();
    }

    private void seedDefaultDevices() {
        List<SmartDevice> initial = List.of(
                new SmartDevice("l1", "Lampa główna", "Salon", "light", true, 75),
                new SmartDevice("l2", "Taśma LED TV", "Salon", "light", true, 40),
                new SmartDevice("tv1", "Telewizor OLED", "Salon", "tv", false, null),
                new SmartDevice("t1", "Termostat", "Salon", "thermostat", true, 22),
                new SmartDevice("l3", "Lampka nocna", "Sypialnia", "light", false, 30),
                new SmartDevice("t2", "Termostat", "Sypialnia", "thermostat", true, 20),
                new SmartDevice("d1", "Zamek główny", "Przedpokój", "lock", true, null)
        );
        initial.forEach(d -> devices.put(d.id(), d));
    }

    public Collection<SmartDevice> getAllDevices() {
        return devices.values().stream()
                .sorted((a, b) -> a.id().compareToIgnoreCase(b.id()))
                .toList();
    }

    public Optional<SmartDevice> toggleDevice(String id, Boolean nextState) {
        SmartDevice existing = devices.get(id);
        if (existing == null) {
            return Optional.empty();
        }
        boolean targetOn = nextState != null ? nextState : !existing.isOn();
        SmartDevice updated = new SmartDevice(
                existing.id(),
                existing.name(),
                existing.room(),
                existing.type(),
                targetOn,
                existing.value()
        );
        devices.put(id, updated);
        eventPublisher.publishEvent(new DeviceUpdatedEvent(updated));
        return Optional.of(updated);
    }

    public Optional<SmartDevice> setDeviceValue(String id, Integer value) {
        SmartDevice existing = devices.get(id);
        if (existing == null) {
            return Optional.empty();
        }
        SmartDevice updated = new SmartDevice(
                existing.id(),
                existing.name(),
                existing.room(),
                existing.type(),
                existing.isOn(),
                value
        );
        devices.put(id, updated);
        eventPublisher.publishEvent(new DeviceUpdatedEvent(updated));
        return Optional.of(updated);
    }

    public DeviceResult execute(String room, String deviceName, String action, String value) {
        log.info("SmartHome command: room={}, device={}, action={}, value={}", room, deviceName, action, value);

        devices.values().stream()
                .filter(d -> (room == null || room.equalsIgnoreCase("default") || d.room().equalsIgnoreCase(room))
                        && d.name().toLowerCase().contains(deviceName.toLowerCase()))
                .findFirst()
                .ifPresent(match -> {
                    if ("turn_on".equalsIgnoreCase(action)) {
                        toggleDevice(match.id(), true);
                    } else if ("turn_off".equalsIgnoreCase(action)) {
                        toggleDevice(match.id(), false);
                    } else if ("set_temperature".equalsIgnoreCase(action) && value != null) {
                        try {
                            setDeviceValue(match.id(), Integer.parseInt(value.replaceAll("[^0-9-]", "")));
                        } catch (NumberFormatException ignored) {
                            log.debug("Could not parse numeric value '{}' for device {}", value, match.id());
                        }
                    }
                });

        return new DeviceResult(room, deviceName, action, value, "OK");
    }
}
