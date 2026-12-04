package pl.hackathon.hub.api;

import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;
import pl.hackathon.hub.ai.AssistantService;
import pl.hackathon.hub.ai.ClaudeCommandParser;
import pl.hackathon.hub.ai.ParsedCommand;
import pl.hackathon.hub.ai.SttService;
import pl.hackathon.hub.model.Device;
import pl.hackathon.hub.model.Member;

/**
 * Bezstanowe API "mozgu" huba dla frontendu (Vue) i backendu kolegow.
 * Dostaje liste urzadzen w ich formacie, zwraca plan automatyzacji (JSON). Niczego sam nie wykonuje.
 */
@RestController
@RequestMapping("/api/ai")
public class AiController {
    private static final Locale PL = Locale.forLanguageTag("pl");

    /** Urzadzenie w formacie frontendu: type light|thermostat|lock|tv|plug|blinds, value = jasnosc % albo temperatura C. */
    public record AiDevice(String id, String name, String room, String type, Boolean isOn, Integer value,
                           List<String> aliases, Boolean adultsOnly) {}

    /** Rozpoznana osoba; role "dorosly" albo "dziecko". null = gosc. */
    public record AiUser(String name, String role) {}

    /** now opcjonalnie, ISO "2026-12-04T18:59:00" - zegar domu (np. przyspieszony na demo). */
    public record AiContext(AiUser user, List<AiDevice> devices, String now) {}

    public record ParseRequest(String text, AiUser user, List<AiDevice> devices, String now) {}

    private final AssistantService assistant;
    private final SttService stt;
    private final ClaudeCommandParser claude;
    private final ObjectMapper json = new ObjectMapper()
            .configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false);

    public AiController(AssistantService assistant, SttService stt, ClaudeCommandParser claude) {
        this.assistant = assistant;
        this.stt = stt;
        this.claude = claude;
    }

    @GetMapping("/status")
    public Map<String, Object> status() {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("claude", claude.isEnabled() && assistant.lastAiError() == null);
        m.put("claudeError", assistant.lastAiError());
        m.put("stt", stt.isConfigured());
        return m;
    }

    /** Tekst -> plan. */
    @PostMapping("/parse")
    public Map<String, Object> parse(@RequestBody ParseRequest body) {
        if (body.text() == null || body.text().isBlank()) return fail("", "Puste polecenie.");
        return plan(body.text().trim(), new AiContext(body.user(), body.devices(), body.now()));
    }

    /** Nagranie -> tekst (Whisper) -> plan. context to JSON AiContext jako zwykle pole formularza. */
    @PostMapping("/voice")
    public Map<String, Object> voice(@RequestParam("audio") MultipartFile audio,
                                     @RequestParam(value = "context", required = false) String context,
                                     @RequestParam(value = "durationMs", required = false) Long durationMs) {
        AiContext ctx;
        try {
            ctx = context == null || context.isBlank() ? new AiContext(null, List.of(), null)
                    : json.readValue(context, AiContext.class);
        } catch (Exception e) {
            return fail("", "Zły format pola context: " + e.getMessage());
        }
        Map<String, Object> t = transcribe(audio, durationMs);
        String text = (String) t.get("text");
        if (t.containsKey("error")) return fail(text, (String) t.get("error"));
        return plan(text, ctx);
    }

    /** Samo rozpoznanie mowy - np. gdy nagrywa natywna aplikacja Android. */
    @PostMapping("/transcribe")
    public Map<String, Object> transcribe(@RequestParam("audio") MultipartFile audio,
                                          @RequestParam(value = "durationMs", required = false) Long durationMs) {
        Map<String, Object> m = new LinkedHashMap<>();
        if (durationMs != null && durationMs < 500) {
            m.put("text", "");
            m.put("error", "Za krótko. Przytrzymaj przycisk i powiedz polecenie.");
            return m;
        }
        try {
            String text = stt.transcribe(audio.getBytes(), audio.getOriginalFilename(), audio.getContentType());
            m.put("text", text);
            if (text.isBlank()) m.put("error", "Nic nie usłyszałem. Spróbuj jeszcze raz.");
        } catch (Exception e) {
            m.put("text", "");
            m.put("error", "Nie udało się rozpoznać mowy: " + e.getMessage());
        }
        return m;
    }

    // ------------------------------------------------------------------

    private Map<String, Object> plan(String text, AiContext ctx) {
        List<Device> devices = toDevices(ctx.devices());
        if (devices.isEmpty()) return fail(text, "Brak listy urządzeń w zapytaniu (pole devices).");
        Member member = toMember(ctx.user());
        LocalDateTime now;
        try {
            now = ctx.now() == null || ctx.now().isBlank() ? LocalDateTime.now() : LocalDateTime.parse(ctx.now());
        } catch (Exception e) {
            now = LocalDateTime.now();
        }

        AssistantService.Understood u = assistant.understand(text, member, devices, now);
        ParsedCommand cmd = u.cmd();
        boolean ok = cmd.understood && u.error() == null;

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("ok", ok);
        out.put("text", text);
        out.put("reply", u.error() != null ? u.error() : cmd.reply);
        out.put("source", u.source());
        if (!ok) return out;

        out.put("summary", cmd.summary == null || cmd.summary.isBlank() ? cmd.reply : cmd.summary);
        Map<String, Object> trigger = new LinkedHashMap<>();
        trigger.put("type", cmd.triggerType);
        if ("at".equals(cmd.triggerType)) trigger.put("time", cmd.time);
        if ("in".equals(cmd.triggerType)) trigger.put("delaySeconds", cmd.delaySeconds);
        trigger.put("repeat", "daily".equals(cmd.repeat) ? "daily" : "once");
        trigger.put("fireAt", fireAt(cmd, now).toString());
        out.put("trigger", trigger);

        List<Map<String, Object>> actions = new ArrayList<>();
        for (ParsedCommand.Act a : cmd.actions) {
            Map<String, Object> act = new LinkedHashMap<>();
            act.put("deviceId", a.deviceId);
            act.put("isOn", a.on);
            Integer value = a.brightness > 0 ? Integer.valueOf(a.brightness)
                    : a.temperature > 0 ? Integer.valueOf(a.temperature) : null;
            act.put("value", value);
            actions.add(act);
        }
        out.put("actions", actions);
        return out;
    }

    /** Kiedy plan pierwszy raz ma sie wykonac (wg zegara z zapytania). */
    private static LocalDateTime fireAt(ParsedCommand cmd, LocalDateTime now) {
        return switch (cmd.triggerType) {
            case "in" -> now.plusSeconds(cmd.delaySeconds);
            case "at" -> {
                LocalDateTime t = now.toLocalDate().atTime(java.time.LocalTime.parse(cmd.time));
                yield t.isAfter(now) ? t : t.plusDays(1);
            }
            default -> now;
        };
    }

    private static Map<String, Object> fail(String text, String reply) {
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("ok", false);
        out.put("text", text);
        out.put("reply", reply);
        return out;
    }

    private static Member toMember(AiUser user) {
        if (user == null || user.name() == null || user.name().isBlank()) return null;
        Member m = new Member();
        m.id = "ctx";
        m.name = user.name();
        m.role = "dziecko".equalsIgnoreCase(user.role()) ? "dziecko" : "dorosly";
        return m;
    }

    /** Format frontendu -> model parsera. Aliasy dopisujemy sami, zeby "swiatlo", "termostat" itp. dzialaly od razu. */
    static List<Device> toDevices(List<AiDevice> list) {
        List<Device> out = new ArrayList<>();
        if (list == null) return out;
        for (AiDevice a : list) {
            if (a == null || a.id() == null || a.name() == null) continue;
            String type = a.type() == null ? "plug" : a.type().toLowerCase(PL);
            String room = a.room() == null ? "" : a.room().toLowerCase(PL);
            List<String> aliases = new ArrayList<>();
            if (a.aliases() != null) a.aliases().forEach(x -> aliases.add(x.toLowerCase(PL)));
            aliases.addAll(switch (type) {
                case "light" -> List.of("światło", "lampa");
                case "thermostat", "heating" -> List.of("termostat", "ogrzewanie", "grzanie", "kaloryfer");
                case "tv" -> List.of("telewizor", "telewizję", "tv");
                case "lock" -> List.of("zamek", "drzwi");
                case "blinds" -> List.of("rolety", "żaluzje");
                default -> List.of();
            });
            String first = a.name().toLowerCase(PL).split(" ")[0];
            if (first.length() > 3) aliases.add(first);
            Device d = new Device(a.id(), type, a.name(), room, aliases);
            d.on = Boolean.TRUE.equals(a.isOn());
            if ("light".equals(type)) d.brightness = a.value();
            if ("thermostat".equals(type) || "heating".equals(type)) d.temperature = a.value();
            d.restricted = a.adultsOnly() != null ? a.adultsOnly() : "lock".equals(type);
            out.add(d);
        }
        return out;
    }
}
