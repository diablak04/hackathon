package com.smarthub.backend.smarthome;

import com.smarthub.backend.household.HubGuard;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Collection;

@RestController
@RequestMapping("/api/v1/devices")
@RequiredArgsConstructor
public class DeviceController {

    private final SmartHomeService smartHomeService;
    private final HubGuard guard;

    public record ToggleRequest(Boolean isOn) {
    }

    public record ValueRequest(Integer value) {
    }

    @GetMapping
    public Collection<SmartHomeService.SmartDevice> listDevices() {
        return smartHomeService.getAllDevices();
    }

    @PostMapping("/{id}/toggle")
    public ResponseEntity<SmartHomeService.SmartDevice> toggleDevice(
            @RequestHeader(value = HubGuard.HEADER, required = false) String token,
            @PathVariable String id,
            @RequestBody(required = false) ToggleRequest body
    ) {
        Boolean nextState = body != null ? body.isOn() : null;
        var device = smartHomeService.getAllDevices().stream().filter(d -> d.id().equals(id)).findFirst();
        if (device.isEmpty()) return ResponseEntity.notFound().build();
        boolean turningOn = nextState != null ? nextState : !device.get().isOn();
        guard.require(token, HubGuard.forDevice(device.get().type(), turningOn));
        return smartHomeService.toggleDevice(id, nextState)
                .map(ResponseEntity::ok)
                .orElseGet(() -> ResponseEntity.notFound().build());
    }

    @PatchMapping("/{id}/value")
    public ResponseEntity<SmartHomeService.SmartDevice> setDeviceValue(
            @RequestHeader(value = HubGuard.HEADER, required = false) String token,
            @PathVariable String id,
            @RequestBody ValueRequest body
    ) {
        guard.require(token, com.smarthub.backend.household.Permission.CONTROL_DEVICES);
        if (body == null || body.value() == null) {
            return ResponseEntity.badRequest().build();
        }
        return smartHomeService.setDeviceValue(id, body.value())
                .map(ResponseEntity::ok)
                .orElseGet(() -> ResponseEntity.notFound().build());
    }
}
