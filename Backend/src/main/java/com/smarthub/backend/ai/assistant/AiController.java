package com.smarthub.backend.ai.assistant;

import com.smarthub.backend.ai.TextToSpeechService;
import com.smarthub.backend.ai.home.SmartDevice;
import com.smarthub.backend.ai.home.SmartHomeAdapter;
import com.smarthub.backend.automation.Automation;
import com.smarthub.backend.automation.AutomationService;
import com.smarthub.backend.automation.HubClock;
import com.smarthub.backend.household.HouseholdDtos.AccessDecision;
import com.smarthub.backend.household.HouseholdService;
import com.smarthub.backend.household.Permission;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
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
import org.springframework.web.servlet.mvc.method.annotation.StreamingResponseBody;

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
    private final SpeakerResolver speakers;
    private final HouseholdService household;
    private final TextToSpeechService tts;

    public AiController(AssistantService assistant, AutomationService automations, HubClock clock,
                        SmartHomeAdapter home, SpeakerResolver speakers, HouseholdService household,
                        TextToSpeechService tts) {
        this.tts = tts;
        this.assistant = assistant;
        this.automations = automations;
        this.clock = clock;
        this.home = home;
        this.speakers = speakers;
        this.household = household;
    }

    private Speaker speaker(String token) {
        return speakers.resolve(token);
    }

    // ---------- polecenia ----------

    public record CommandRequest(String text, String room) {
    }

    @PostMapping("/command")
    public AssistantService.Reply command(@RequestHeader(value = SESSION, required = false) String token,
                                          @RequestBody CommandRequest r) {
        Speaker who = speaker(token);
        return assistant.handle(r.text(), who, r.room());
    }

    @PostMapping("/voice")
    public AssistantService.Reply voice(@RequestHeader(value = SESSION, required = false) String token,
                                        @RequestParam("audio") MultipartFile audio,
                                        @RequestParam(value = "durationMs", required = false) Long durationMs,
                                        @RequestParam(value = "room", required = false) String room,
                                        @RequestParam(value = "wake", required = false, defaultValue = "false") String wake) throws Exception {
        Speaker who = speaker(token);
        // "detected" = slowo wybudzajace wykryl openWakeWord (/ws/wake); "true" = "Hej Dom" sprawdza Whisper
        if ("detected".equals(wake)) {
            if (who.present().isEmpty()) {
                return new AssistantService.Reply(false, "", "", AssistantService.WAKE_IGNORED, null, List.of(), List.of(), "locked");
            }
            return assistant.handleDetected(audio.getBytes(), audio.getOriginalFilename(), audio.getContentType(), who, room);
        }
        if ("true".equals(wake)) {
            // nasluch "Hej Dom" tylko przy odblokowanym hubie - inaczej nie wysylamy rozmow z pokoju do STT
            if (who.present().isEmpty()) {
                return new AssistantService.Reply(false, "", "", AssistantService.WAKE_IGNORED, null, List.of(), List.of(), "locked");
            }
            return assistant.handleWake(audio.getBytes(), audio.getOriginalFilename(), audio.getContentType(), who, room);
        }
        return assistant.handleVoice(audio.getBytes(), audio.getOriginalFilename(), audio.getContentType(),
                durationMs, who, room);
    }

    // ---------- glos huba ----------

    /**
     * Naturalny glos (MP3, strumieniowo - tablet zaczyna mowic od pierwszego kawalka). GET, bo odtwarza go
     * {@code <audio src>}, ktory nie wysyla naglowkow - bilet Face ID w parametrze {@code s}.
     * 204 = brak edge-tts -> front mowi glosem przegladarki.
     */
    @GetMapping("/tts")
    public ResponseEntity<StreamingResponseBody> speak(@RequestHeader(value = SESSION, required = false) String header,
                                                       @RequestParam(value = "s", required = false) String ticket,
                                                       @RequestParam("text") String text,
                                                       @RequestParam(value = "voice", required = false) String voice) {
        if (speaker(header != null ? header : ticket).present().isEmpty()) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        }
        return tts.start(text, voice)
                .<ResponseEntity<StreamingResponseBody>>map(speech -> ResponseEntity.ok()
                        .contentType(MediaType.valueOf("audio/mpeg"))
                        .header("Cache-Control", "no-store")
                        .body(speech::writeTo))
                .orElseGet(() -> ResponseEntity.noContent().build());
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
        assistant.forgetRecent();
        return Map.of("ok", true);
    }
}
