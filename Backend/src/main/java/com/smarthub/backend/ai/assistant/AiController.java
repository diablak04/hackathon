package com.smarthub.backend.ai.assistant;

import com.smarthub.backend.ai.home.SmartDevice;
import com.smarthub.backend.ai.home.SmartHomeAdapter;
import com.smarthub.backend.automation.Automation;
import com.smarthub.backend.automation.AutomationService;
import com.smarthub.backend.automation.HubClock;
import com.smarthub.backend.household.HouseholdDtos.AccessDecision;
import com.smarthub.backend.household.HouseholdDtos.MemberDto;
import com.smarthub.backend.household.HouseholdService;
import com.smarthub.backend.household.HubSessionService;
import com.smarthub.backend.household.HubSessionService.HubSession;
import com.smarthub.backend.household.Permission;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.time.LocalTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Asystent AI: polecenia tekstem i glosem. Kto mowi - WYLACZNIE z biletu Face ID w naglowku X-Hub-Session
 * (bez biletu hub jest zablokowany i AI tylko rozmawia). Klient nie moze podac imienia ani roli sam.
 */
@RestController
@RequestMapping("/api/v1/ai")
public class AiController {

    static final String SESSION = "X-Hub-Session";

    private final AssistantService assistant;
    private final AutomationService automations;
    private final HubClock clock;
    private final SmartHomeAdapter home;
    private final HubSessionService sessions;
    private final HouseholdService household;

    public AiController(AssistantService assistant, AutomationService automations, HubClock clock,
                        SmartHomeAdapter home, HubSessionService sessions, HouseholdService household) {
        this.assistant = assistant;
        this.automations = automations;
        this.clock = clock;
        this.home = home;
        this.sessions = sessions;
        this.household = household;
    }

    /** Kto stoi przed hubem wg biletu (puste = zablokowany). */
    private record Speaker(String name, String role, List<java.util.UUID> present) {
    }

    private Speaker speaker(String token) {
        if (token == null || token.isBlank()) return new Speaker(null, null, List.of());
        return sessions.get(token).map(this::speaker).orElse(new Speaker(null, null, List.of()));
    }

    private Speaker speaker(HubSession s) {
        MemberDto m = s.primary() == null ? null : household.getMember(s.primary());
        return new Speaker(m == null ? null : m.name(), m == null ? null : m.role(), s.present());
    }

    // ---------- polecenia ----------

    public record CommandRequest(String text, String room) {
    }

    @PostMapping("/command")
    public AssistantService.Reply command(@RequestHeader(value = SESSION, required = false) String token,
                                          @RequestBody CommandRequest r) {
        Speaker who = speaker(token);
        return assistant.handle(r.text(), who.name(), who.role(), who.present(), r.room());
    }

    @PostMapping("/voice")
    public AssistantService.Reply voice(@RequestHeader(value = SESSION, required = false) String token,
                                        @RequestParam("audio") MultipartFile audio,
                                        @RequestParam(value = "durationMs", required = false) Long durationMs,
                                        @RequestParam(value = "room", required = false) String room) throws Exception {
        Speaker who = speaker(token);
        return assistant.handleVoice(audio.getBytes(), audio.getOriginalFilename(), audio.getContentType(),
                durationMs, who.name(), who.role(), who.present(), room);
    }

    // ---------- podglad stanu ----------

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
    public ResponseEntity<Map<String, Object>> cancel(@RequestHeader(value = SESSION, required = false) String token,
                                                      @PathVariable String id) {
        Speaker who = speaker(token);
        AccessDecision d = who.present().isEmpty()
                ? new AccessDecision(false, "Hub jest zablokowany – najpierw spójrz w kamerę.")
                : household.checkAll(who.present(), Permission.MANAGE_AUTOMATIONS);
        if (!d.allowed()) return ResponseEntity.status(HttpStatus.FORBIDDEN).body(Map.of("error", d.reason()));
        return ResponseEntity.ok(Map.of("ok", automations.cancel(id)));
    }

    // ---------- demo (prezentacja na hackathonie) ----------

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
        home.resetDemo();
        automations.clear();
        clock.reset();
        return Map.of("ok", true);
    }
}
