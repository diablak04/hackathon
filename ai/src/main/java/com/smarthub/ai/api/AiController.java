package com.smarthub.ai.api;

import com.smarthub.ai.assistant.AssistantService;
import com.smarthub.ai.automation.Automation;
import com.smarthub.ai.automation.AutomationService;
import com.smarthub.ai.automation.HubClock;
import com.smarthub.ai.faces.FaceStore;
import com.smarthub.ai.home.SimulatedHome;
import com.smarthub.ai.home.SmartDevice;
import java.time.LocalTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.CrossOrigin;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/**
 * API modulu AI (do testow i do pozniejszego wpiecia). Strona testowa: http://localhost:8081/
 */
@RestController
@RequestMapping("/api/ai")
@CrossOrigin(originPatterns = "*")
public class AiController {
    private final AssistantService assistant;
    private final AutomationService automations;
    private final HubClock clock;
    private final SimulatedHome home;
    private final FaceStore faces;

    public AiController(AssistantService assistant, AutomationService automations, HubClock clock,
                        SimulatedHome home, FaceStore faces) {
        this.assistant = assistant;
        this.automations = automations;
        this.clock = clock;
        this.home = home;
        this.faces = faces;
    }

    // ---------- polecenia ----------

    /** user/role z rozpoznawania twarzy; user null = gosc. */
    public record CommandRequest(String text, String user, String role, String room) {
    }

    @PostMapping("/command")
    public AssistantService.Reply command(@RequestBody CommandRequest r) {
        return assistant.handle(r.text(), r.user(), r.role(), r.room());
    }

    @PostMapping("/voice")
    public AssistantService.Reply voice(@RequestParam("audio") MultipartFile audio,
                                        @RequestParam(value = "durationMs", required = false) Long durationMs,
                                        @RequestParam(value = "user", required = false) String user,
                                        @RequestParam(value = "role", required = false) String role,
                                        @RequestParam(value = "room", required = false) String room) throws Exception {
        return assistant.handleVoice(audio.getBytes(), audio.getOriginalFilename(), audio.getContentType(),
                durationMs, user, role, room);
    }

    // ---------- podglad stanu (strona testowa) ----------

    @GetMapping("/state")
    public Map<String, Object> state() {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("devices", home.devices());
        m.put("automations", automations.list());
        m.put("history", home.history());
        m.put("clock", Map.of("now", clock.now().toString(), "speed", clock.speed(), "demo", clock.isDemo()));
        m.put("status", assistant.status());
        return m;
    }

    @GetMapping("/devices")
    public List<SmartDevice> devices() {
        return home.devices();
    }

    @GetMapping("/automations")
    public List<Automation> automations() {
        return automations.list();
    }

    @DeleteMapping("/automations/{id}")
    public Map<String, Object> cancel(@PathVariable String id) {
        return Map.of("ok", automations.cancel(id));
    }

    public record ClockChange(String time, Double speed, Boolean reset) {
    }

    /** Zegar demo: {"time":"18:59","speed":10} albo {"reset":true}. */
    @PostMapping("/clock")
    public Map<String, Object> clock(@RequestBody ClockChange c) {
        if (Boolean.TRUE.equals(c.reset())) clock.reset();
        else clock.set(c.time() == null || c.time().isBlank() ? null : LocalTime.parse(c.time()), c.speed());
        automations.reschedule();
        return Map.of("now", clock.now().toString(), "speed", clock.speed());
    }

    /** Reset demo: urzadzenia do stanu poczatkowego, automatyzacje wyczyszczone (domownicy zostaja). */
    @PostMapping("/reset")
    public Map<String, Object> reset() {
        home.reset();
        automations.clear();
        clock.reset();
        return Map.of("ok", true);
    }

    // ---------- domownicy i twarze ----------

    @GetMapping("/members")
    public List<FaceStore.MemberInfo> members() {
        return faces.members();
    }

    public record NewMember(String name, String role) {
    }

    @PostMapping("/members")
    public ResponseEntity<FaceStore.MemberInfo> addMember(@RequestBody NewMember m) {
        if (m.name() == null || m.name().isBlank()) return ResponseEntity.badRequest().build();
        return ResponseEntity.ok(faces.add(m.name(), m.role()));
    }

    @DeleteMapping("/members/{id}")
    public Map<String, Object> removeMember(@PathVariable String id) {
        return Map.of("ok", faces.remove(id));
    }

    public record FaceSample(List<Double> embedding) {
    }

    @PostMapping("/members/{id}/faces")
    public ResponseEntity<Map<String, Object>> addFace(@PathVariable String id, @RequestBody FaceSample s) {
        if (s.embedding() == null || s.embedding().size() < 64) return ResponseEntity.badRequest().build();
        return faces.addFace(id, s.embedding()) ? ResponseEntity.ok(Map.of("ok", true)) : ResponseEntity.notFound().build();
    }

    @GetMapping("/faces")
    public List<FaceStore.Member> faces() {
        return faces.all();
    }
}
