package com.smarthub.ai.assistant;

import com.smarthub.ai.automation.Automation;
import com.smarthub.ai.automation.AutomationService;
import com.smarthub.ai.home.HomePort;
import com.smarthub.ai.home.SmartDevice;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.stereotype.Component;

/**
 * Narzedzia, ktorymi model steruje domem. Kontekst wywolania (TurnContext) niesie: kto mowi, jakie polecenie,
 * oraz liste tego, co AI faktycznie zrobilo - zeby bylo widac wykonanie, a nie tylko odpowiedz.
 */
@Component
public class AiTools {

    static final String TURN = "turn";

    private final HomePort home;
    private final AutomationService automations;

    public AiTools(HomePort home, AutomationService automations) {
        this.home = home;
        this.automations = automations;
    }

    /** Jedna akcja automatyzacji, tak jak widzi ja model. */
    public record ActionParam(
            @ToolParam(description = "Device id from the device list, e.g. l1") String deviceId,
            @ToolParam(description = "true = turn on / lock, false = turn off / unlock; omit to keep", required = false) Boolean on,
            @ToolParam(description = "Brightness 1-100 for lights or temperature in Celsius for thermostats; omit to keep", required = false) Integer value
    ) {
    }

    private static final java.util.regex.Pattern ONLY_LIGHTS = java.util.regex.Pattern.compile(
            "(świat[łl]|swiat[łl]|lamp|led)", java.util.regex.Pattern.CASE_INSENSITIVE | java.util.regex.Pattern.UNICODE_CASE);
    private static final java.util.regex.Pattern OTHER_DEVICES = java.util.regex.Pattern.compile(
            "(telewiz|tv\\b|termostat|ogrzew|grzej|drzwi|zam(ek|kn)|wszystko)",
            java.util.regex.Pattern.CASE_INSENSITIVE | java.util.regex.Pattern.UNICODE_CASE);
    private static final java.util.regex.Pattern DAILY = java.util.regex.Pattern.compile(
            "(codzienn|ka[żz]dego dnia|ka[żz]dy dzie[ńn]|co dzie[ńn]|co rano|co wiecz[oó]r|zawsze o|w ka[żz]dy)",
            java.util.regex.Pattern.CASE_INSENSITIVE | java.util.regex.Pattern.UNICODE_CASE);

    @Tool(description = "Immediately controls ONE device (light, thermostat, tv, lock). Use only for commands that should "
            + "happen now. For anything with a time (at 19:00, in 5 minutes, every day) use scheduleAutomation instead.")
    public String controlDevice(
            @ToolParam(description = "Device id from the device list, e.g. l1") String deviceId,
            @ToolParam(description = "true = turn on / lock, false = turn off / unlock; omit to keep", required = false) Boolean on,
            @ToolParam(description = "Brightness 1-100 for lights or temperature in Celsius for thermostats; omit to keep", required = false) Integer value,
            ToolContext toolContext
    ) {
        TurnContext turn = turn(toolContext);
        Optional<SmartDevice> device = home.byId(deviceId);
        if (device.isEmpty()) return "ERROR: unknown deviceId " + deviceId + ". Use ids from the device list.";
        if (device.get().adultsOnly && !turn.adult()) {
            turn.denied().add(device.get().name);
            return "DENIED: only adults may control " + device.get().name + ". Kindly explain this to the child.";
        }
        SmartDevice after = home.apply(deviceId, on, value, turn.actorLabel());
        turn.done().add(new TurnContext.Done("now", deviceId, on, value, null, null));
        return "OK: " + after.name + " is now " + (after.isOn ? "on/locked" : "off/unlocked")
                + (after.value != null ? ", value " + after.value : "");
    }

    @Tool(description = "Creates a home automation that the house runs by itself later: at a time (triggerType=at, "
            + "time HH:mm 24h) or after a delay (triggerType=in, delaySeconds). repeat=daily for 'every day', else once. "
            + "One automation may contain several actions. Example: 'o 19 zgaś światło' -> triggerType=at, time=19:00, "
            + "actions=[{deviceId:l1,on:false}].")
    public String scheduleAutomation(
            @ToolParam(description = "Short Polish description for the list, imperative, e.g. 'O 19:00 zgaś lampę główną'") String summary,
            @ToolParam(description = "at | in") String triggerType,
            @ToolParam(description = "HH:mm (24h) when triggerType=at", required = false) String time,
            @ToolParam(description = "Seconds when triggerType=in", required = false) Integer delaySeconds,
            @ToolParam(description = "once | daily", required = false) String repeat,
            @ToolParam(description = "What to do when it fires") List<ActionParam> actions,
            ToolContext toolContext
    ) {
        TurnContext turn = turn(toolContext);
        Automation a = new Automation();
        a.summary = summary;
        a.triggerType = triggerType;
        a.time = time;
        a.delaySeconds = delaySeconds;
        // Maly model potrafi ustawic "daily" bez powodu - powtarzanie tylko, gdy uzytkownik je wypowiedzial.
        a.repeat = "daily".equalsIgnoreCase(repeat) && DAILY.matcher(turn.command()).find() ? "daily" : "once";
        a.command = turn.command();
        a.source = turn.source();
        a.ownerName = turn.userName();
        a.actions = new ArrayList<>();
        if (actions != null) {
            for (ActionParam p : actions) a.actions.add(new Automation.Action(p.deviceId(), p.on(), p.value()));
        }
        // "zgaś światło" dotyczy tylko oświetlenia - maly model potrafi dorzucic telewizor czy termostat.
        if (ONLY_LIGHTS.matcher(turn.command()).find() && !OTHER_DEVICES.matcher(turn.command()).find()) {
            a.actions.removeIf(x -> home.byId(x.deviceId()).map(d -> !d.isLight()).orElse(false));
        }
        String error = automations.create(a, turn.adult());
        if (error != null) {
            if (error.startsWith("Tylko dorośli")) turn.denied().add(error);
            return "ERROR: " + error;
        }
        turn.done().add(new TurnContext.Done("automation", null, null, null, a.id, a.summary));
        return "OK: automation " + a.id + " scheduled, first run " + a.nextFire;
    }

    @Tool(description = "Lists active home automations (id | description | next run | repeat).")
    public List<String> listAutomations() {
        return automations.active().stream()
                .map(a -> a.id + " | " + a.summary + " | next: " + a.nextFire + " | " + a.repeat)
                .toList();
    }

    @Tool(description = "Cancels an active automation by id (get ids from listAutomations).")
    public String cancelAutomation(@ToolParam(description = "Automation id") String id, ToolContext toolContext) {
        boolean ok = automations.cancel(id);
        if (ok) turn(toolContext).done().add(new TurnContext.Done("cancel", null, null, null, id, null));
        return ok ? "OK: cancelled " + id : "ERROR: no active automation " + id;
    }

    private static TurnContext turn(ToolContext ctx) {
        Object t = ctx == null ? null : ctx.getContext().get(TURN);
        return t instanceof TurnContext tc ? tc : TurnContext.anonymous("");
    }
}
