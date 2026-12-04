package pl.hackathon.hub.ai;

import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import pl.hackathon.hub.home.DemoClock;
import pl.hackathon.hub.home.HomeService;
import pl.hackathon.hub.model.Device;
import pl.hackathon.hub.model.Member;
import pl.hackathon.hub.model.Rule;

/** Polecenie domownika -> (Claude albo parser zapasowy) -> akcja od razu albo zapisana regula. */
@Service
public class AssistantService {
    private static final Logger log = LoggerFactory.getLogger(AssistantService.class);
    private static final DateTimeFormatter HM = DateTimeFormatter.ofPattern("HH:mm");

    private final HomeService home;
    private final DemoClock clock;
    private final ClaudeCommandParser claude;
    private volatile String lastAiError;

    public AssistantService(HomeService home, DemoClock clock, ClaudeCommandParser claude) {
        this.home = home;
        this.clock = clock;
        this.claude = claude;
    }

    public String lastAiError() {
        return lastAiError;
    }

    /** Wynik zrozumienia polecenia: plan + kto go zrozumial (claude/regex) + ewentualny blad walidacji. */
    public record Understood(ParsedCommand cmd, String source, String error) {}

    /** Bezstanowo: tekst + osoba + urzadzenia -> plan automatyzacji. Nic nie wykonuje. */
    public Understood understand(String text, Member member, List<Device> devices, java.time.LocalDateTime now) {
        String source = "claude";
        ParsedCommand cmd;
        try {
            if (!claude.isEnabled()) throw new IllegalStateException("AI wyłączone (HUB_AI_ENABLED=false)");
            cmd = claude.parse(text, member, devices, now);
            lastAiError = null;
        } catch (Exception e) {
            log.warn("Claude niedostepny, uzywam parsera zapasowego: {}", e.toString());
            lastAiError = e.getMessage();
            source = "regex";
            cmd = RegexCommandParser.parse(text, member, devices);
        }
        if (cmd.understood && cmd.actions != null) {
            // Model moze zwrocic nieznane id mimo schematu (albo parser zapasowy pomylic typ) - odfiltruj.
            cmd.actions.removeIf(a -> devices.stream().noneMatch(d -> d.id.equals(a.deviceId)));
            if (cmd.actions.isEmpty()) {
                cmd.understood = false;
                cmd.reply = "Nie znalazłem takiego urządzenia w domu.";
            }
        }
        String error = cmd.understood ? validate(cmd) : null;
        if (error == null && cmd.understood && member != null && !member.isAdult()) {
            for (ParsedCommand.Act a : cmd.actions) {
                Device d = devices.stream().filter(x -> x.id.equals(a.deviceId)).findFirst().orElseThrow();
                if (d.restricted) {
                    error = "Tylko dorośli mogą sterować: " + d.name + ".";
                    break;
                }
            }
        }
        return new Understood(cmd, source, error);
    }

    public Map<String, Object> handle(String text, String memberId) {
        Member member = home.member(memberId).orElse(null);
        List<Device> devices = home.devices();
        Understood u = understand(text, member, devices, clock.now());
        ParsedCommand cmd = u.cmd();
        String source = u.source();

        String who = member != null ? member.name : "Gość";
        home.addLog("command", who + ": „" + text + "”");

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("text", text);
        result.put("source", source);

        if (!cmd.understood || cmd.actions == null || cmd.actions.isEmpty()) {
            result.put("ok", false);
            result.put("reply", cmd.reply);
            home.changed();
            return result;
        }

        String error = u.error();
        if (error == null && "now".equals(cmd.triggerType)) {
            for (ParsedCommand.Act a : cmd.actions) {
                error = home.setDevice(a.deviceId, a.on, a.brightness > 0 ? a.brightness : null, member,
                        "polecenie " + who);
                if (error != null) break;
            }
        } else if (error == null) {
            Rule rule = new Rule();
            rule.ownerId = member != null ? member.id : null;
            rule.ownerName = member != null ? member.name : null;
            rule.command = text;
            rule.summary = cmd.summary != null && !cmd.summary.isBlank() ? cmd.summary : cmd.reply;
            rule.triggerType = cmd.triggerType;
            rule.time = "at".equals(cmd.triggerType) ? cmd.time : null;
            rule.delaySeconds = "in".equals(cmd.triggerType) ? cmd.delaySeconds : null;
            rule.repeat = "daily".equals(cmd.repeat) ? "daily" : "once";
            for (ParsedCommand.Act a : cmd.actions) {
                rule.actions.add(new Rule.Action(a.deviceId, a.on, a.brightness > 0 ? a.brightness : null));
            }
            error = home.addRule(rule, member);
            if (error == null) result.put("ruleId", rule.id);
        }

        result.put("ok", error == null);
        result.put("reply", error == null ? cmd.reply : error);
        home.changed();
        return result;
    }

    private static String validate(ParsedCommand cmd) {
        switch (cmd.triggerType == null ? "" : cmd.triggerType) {
            case "now":
                return null;
            case "at":
                try {
                    LocalTime.parse(cmd.time, HM);
                    return null;
                } catch (Exception e) {
                    return "Nie zrozumiałem godziny. Powiedz np. „o 19:00”.";
                }
            case "in":
                return cmd.delaySeconds > 0 ? null : "Nie zrozumiałem, za ile czasu.";
            default:
                return "Nie zrozumiałem, kiedy to zrobić.";
        }
    }
}
