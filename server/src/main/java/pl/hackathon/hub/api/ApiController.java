package pl.hackathon.hub.api;

import java.time.LocalTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;
import pl.hackathon.hub.ai.AssistantService;
import pl.hackathon.hub.ai.ClaudeCommandParser;
import pl.hackathon.hub.ai.SttService;
import pl.hackathon.hub.home.DemoClock;
import pl.hackathon.hub.home.EventHub;
import pl.hackathon.hub.home.HomeService;
import pl.hackathon.hub.home.TuyaCloudDriver;
import pl.hackathon.hub.model.Member;

@RestController
@RequestMapping("/api")
public class ApiController {
    private final HomeService home;
    private final EventHub events;
    private final DemoClock clock;
    private final AssistantService assistant;
    private final SttService stt;
    private final ClaudeCommandParser claude;
    private final TuyaCloudDriver tuya;

    public ApiController(HomeService home, EventHub events, DemoClock clock, AssistantService assistant,
                         SttService stt, ClaudeCommandParser claude, TuyaCloudDriver tuya) {
        this.home = home;
        this.events = events;
        this.clock = clock;
        this.assistant = assistant;
        this.stt = stt;
        this.claude = claude;
        this.tuya = tuya;
    }

    // ---------- Stan ----------

    @GetMapping("/state")
    public Map<String, Object> state() {
        Map<String, Object> s = new LinkedHashMap<>(home.snapshot());
        Map<String, Object> status = new LinkedHashMap<>();
        status.put("ai", claude.isEnabled());
        status.put("aiError", assistant.lastAiError());
        status.put("stt", stt.isConfigured());
        status.put("realBulb", tuya.isConfigured());
        s.put("status", status);
        return s;
    }

    @GetMapping("/events")
    public SseEmitter events() {
        SseEmitter emitter = events.subscribe();
        events.send("state", home.snapshot());
        return emitter;
    }

    // ---------- Urzadzenia ----------

    public record DeviceChange(Boolean on, Integer brightness, String memberId) {}

    @PostMapping("/devices/{id}")
    public ResponseEntity<Map<String, Object>> setDevice(@PathVariable String id, @RequestBody DeviceChange body) {
        Member actor = home.member(body.memberId()).orElse(null);
        boolean on = body.on() == null || body.on();
        String err = home.setDevice(id, on, body.brightness(), actor, actor != null ? actor.name + " ręcznie" : "ręcznie");
        return err == null ? ResponseEntity.ok(Map.of("ok", true)) : ResponseEntity.badRequest().body(Map.of("ok", false, "error", err));
    }

    // ---------- Polecenia ----------

    public record CommandRequest(String text, String memberId) {}

    @PostMapping("/command")
    public Map<String, Object> command(@RequestBody CommandRequest body) {
        if (body.text() == null || body.text().isBlank()) return Map.of("ok", false, "reply", "Puste polecenie.");
        return assistant.handle(body.text().trim(), body.memberId());
    }

    @PostMapping("/voice")
    public Map<String, Object> voice(@RequestParam("audio") MultipartFile audio,
                                     @RequestParam(value = "memberId", required = false) String memberId,
                                     @RequestParam(value = "durationMs", required = false) Long durationMs) {
        if (durationMs != null && durationMs < 500) {
            return Map.of("ok", false, "reply", "Za krótko. Przytrzymaj przycisk i powiedz polecenie.");
        }
        String text;
        try {
            text = stt.transcribe(audio.getBytes(), audio.getOriginalFilename(), audio.getContentType());
        } catch (Exception e) {
            return Map.of("ok", false, "reply", "Nie udało się rozpoznać mowy: " + e.getMessage());
        }
        if (text.isBlank()) return Map.of("ok", false, "reply", "Nic nie usłyszałem. Spróbuj jeszcze raz.");
        return assistant.handle(text, memberId);
    }

    // ---------- Reguly ----------

    @DeleteMapping("/rules/{id}")
    public Map<String, Object> cancelRule(@PathVariable String id) {
        return Map.of("ok", home.cancelRule(id));
    }

    // ---------- Domownicy i twarze ----------

    public record NewMember(String name, String role) {}

    @PostMapping("/members")
    public ResponseEntity<Object> addMember(@RequestBody NewMember body) {
        if (body.name() == null || body.name().isBlank()) return ResponseEntity.badRequest().body(Map.of("error", "Podaj imię."));
        Member m = home.addMember(body.name(), body.role());
        return ResponseEntity.ok(Map.of("id", m.id, "name", m.name, "role", m.role));
    }

    @DeleteMapping("/members/{id}")
    public Map<String, Object> removeMember(@PathVariable String id) {
        return Map.of("ok", home.removeMember(id));
    }

    public record FaceSample(List<Double> embedding) {}

    @PostMapping("/members/{id}/faces")
    public Map<String, Object> addFace(@PathVariable String id, @RequestBody FaceSample body) {
        return Map.of("ok", home.addFace(id, body.embedding()));
    }

    @GetMapping("/faces")
    public List<Map<String, Object>> faces() {
        return home.faces();
    }

    // ---------- Demo ----------

    public record ClockChange(String time, Double speed, Boolean reset) {}

    @PostMapping("/clock")
    public Map<String, Object> clock(@RequestBody ClockChange body) {
        if (Boolean.TRUE.equals(body.reset())) {
            clock.reset();
        } else {
            LocalTime t = body.time() == null || body.time().isBlank() ? null : LocalTime.parse(body.time());
            clock.set(t, body.speed());
        }
        home.changed();
        return Map.of("now", clock.now().toString(), "speed", clock.speed());
    }

    @PostMapping("/demo/reset")
    public Map<String, Object> resetDemo() {
        clock.reset();
        home.resetDemo();
        return Map.of("ok", true);
    }
}
