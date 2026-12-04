package com.smarthub.backend.api;

import com.smarthub.backend.ai.SpeechToTextService;
import com.smarthub.backend.automation.Automation;
import com.smarthub.backend.automation.AutomationService;
import com.smarthub.backend.automation.HubClock;
import com.smarthub.backend.faces.FaceRepository;
import com.smarthub.backend.smarthome.SmartDevice;
import com.smarthub.backend.smarthome.SmartHomeService;
import com.smarthub.backend.ws.HubBroadcaster;
import java.time.LocalTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * REST dla tabletu: urzadzenia, automatyzacje wygenerowane przez AI, zegar demo, baza twarzy.
 * Zmiany na zywo ida tez przez WebSocket /ws/hub (UI_CARD).
 */
@RestController
@RequestMapping("/api/v1")
@RequiredArgsConstructor
public class HubApiController {
    private final SmartHomeService smartHome;
    private final AutomationService automations;
    private final HubClock clock;
    private final HubBroadcaster broadcaster;
    private final FaceRepository faces;
    private final SpeechToTextService stt;

    @Value("${spring.ai.anthropic.api-key:}")
    private String anthropicKey;
    @Value("${spring.ai.openai.api-key:}")
    private String openAiKey;

    // ---------- Urzadzenia ----------

    @GetMapping("/devices")
    public List<SmartDevice> devices() {
        return smartHome.devices();
    }

    public record DeviceChange(Boolean isOn, Integer value) {
    }

    @PostMapping("/devices/{id}")
    public ResponseEntity<SmartHomeService.DeviceResult> setDevice(@PathVariable String id, @RequestBody DeviceChange body) {
        SmartHomeService.DeviceResult r = smartHome.apply(id, body.isOn(), body.value(), "panel");
        return "NOT_FOUND".equals(r.status()) ? ResponseEntity.notFound().build() : ResponseEntity.ok(r);
    }

    // ---------- Automatyzacje ----------

    @GetMapping("/automations")
    public List<Automation> automations() {
        return automations.list();
    }

    @DeleteMapping("/automations/{id}")
    public Map<String, Object> cancel(@PathVariable String id) {
        return Map.of("ok", automations.cancel(id));
    }

    // ---------- Zegar demo ----------

    public record ClockChange(String time, Double speed, Boolean reset) {
    }

    /** {"time":"18:59","speed":10} albo {"reset":true}. */
    @PostMapping("/clock")
    public Map<String, Object> clock(@RequestBody ClockChange body) {
        if (Boolean.TRUE.equals(body.reset())) clock.reset();
        else clock.set(body.time() == null || body.time().isBlank() ? null : LocalTime.parse(body.time()), body.speed());
        automations.reschedule();
        broadcaster.clockChanged();
        return broadcaster.clockInfo();
    }

    @GetMapping("/clock")
    public Map<String, Object> clockNow() {
        return broadcaster.clockInfo();
    }

    // ---------- Status AI ----------

    @GetMapping("/ai/status")
    public Map<String, Object> status() {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("claude", anthropicKey != null && !anthropicKey.isBlank() && !anthropicKey.startsWith("demo"));
        m.put("openai", openAiKey != null && !openAiKey.isBlank() && !openAiKey.startsWith("demo"));
        m.put("stt", stt.isConfigured());
        m.put("activeAutomations", automations.active().size());
        return m;
    }

    // ---------- Domownicy i twarze ----------

    @GetMapping("/members")
    public List<FaceRepository.Member> members() {
        return faces.members();
    }

    public record NewMember(String name, String role) {
    }

    @PostMapping("/members")
    public ResponseEntity<FaceRepository.Member> addMember(@RequestBody NewMember body) {
        if (body.name() == null || body.name().isBlank()) return ResponseEntity.badRequest().build();
        return ResponseEntity.ok(faces.addMember(body.name(), body.role()));
    }

    @DeleteMapping("/members/{id}")
    public Map<String, Object> removeMember(@PathVariable UUID id) {
        return Map.of("ok", faces.removeMember(id));
    }

    public record FaceSample(List<Double> embedding) {
    }

    @PostMapping("/members/{id}/faces")
    public ResponseEntity<Map<String, Object>> addFace(@PathVariable UUID id, @RequestBody FaceSample body) {
        if (body.embedding() == null || body.embedding().size() < 64) return ResponseEntity.badRequest().build();
        return faces.addFace(id, body.embedding())
                ? ResponseEntity.ok(Map.of("ok", true))
                : ResponseEntity.notFound().build();
    }

    /** Wszyscy domownicy z wektorami twarzy - frontend porownuje je z kamera. */
    @GetMapping("/faces")
    public List<FaceRepository.FaceRecord> faces() {
        return faces.faces();
    }
}
