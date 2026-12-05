package com.smarthub.backend.smarthome;

import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

/**
 * Abstraction layer over smart home providers (Home Assistant, MQTT, Matter).
 */
@Slf4j
@Service
public class SmartHomeService {

    public record DeviceResult(String room, String deviceName, String action, String value, String status) {
    }

    public DeviceResult execute(String room, String deviceName, String action, String value) {
        log.info("SmartHome command: room={}, device={}, action={}, value={}", room, deviceName, action, value);
        // TODO: Wire Home Assistant WebSocket / REST or MQTT adapter here
        return new DeviceResult(room, deviceName, action, value, "OK");
    }
}
