package com.smarthub.backend.ai;

import com.smarthub.backend.automation.Automation;
import com.smarthub.backend.automation.AutomationService;
import com.smarthub.backend.brief.DailyBriefService;
import com.smarthub.backend.smarthome.SmartDevice;
import com.smarthub.backend.smarthome.SmartHomeService;
import com.smarthub.backend.ws.ClientSession;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.stereotype.Component;

/**
 * Spring AI tools exposed to the LLM for smart home control, automations and daily brief queries.
 */
@Component
@RequiredArgsConstructor
public class AssistantTools {

    private final SmartHomeService smartHomeService;
    private final DailyBriefService dailyBriefService;
    private final AutomationService automationService;

    /** Jedna akcja automatyzacji, tak jak ja widzi model. */
    public record ActionParam(
            @ToolParam(description = "Device id from the device list, e.g. l1") String deviceId,
            @ToolParam(description = "true = turn on / lock, false = turn off / unlock, null = keep", required = false) Boolean on,
            @ToolParam(description = "Brightness 1-100 for lights or temperature in Celsius for thermostats, null = keep", required = false) Integer value
    ) {
    }

    @Tool(description = "Immediately controls a smart home device (light, thermostat, tv, lock). "
            + "Use ONLY for commands that should happen now. For anything with a time (at 19:00, in 5 minutes, every day) use scheduleAutomation.")
    public String controlDevice(
            @ToolParam(description = "Device id from the device list, e.g. l1") String deviceId,
            @ToolParam(description = "true = turn on / lock, false = turn off / unlock, null = keep", required = false) Boolean on,
            @ToolParam(description = "Brightness 1-100 for lights or temperature in Celsius for thermostats, null = keep", required = false) Integer value,
            ToolContext toolContext
    ) {
        Optional<SmartDevice> device = smartHomeService.byId(deviceId);
        if (device.isEmpty()) return "ERROR: unknown deviceId " + deviceId;
        ClientSession session = session(toolContext);
        if (device.get().adultsOnly && session != null && !session.isAdult()) {
            return "DENIED: only adults may control " + device.get().name + ". Explain this kindly to the child.";
        }
        SmartHomeService.DeviceResult result = smartHomeService.apply(deviceId, on, value,
                "AI" + (session != null && session.getUserName() != null ? " (" + session.getUserName() + ")" : ""));
        if (session != null) session.sendUiCard("DEVICE_STATUS", result);
        return "OK: " + result;
    }

    @Tool(description = "Creates a home automation that runs later: at a given time (triggerType=at, time HH:mm, 24h) "
            + "or after a delay (triggerType=in, delaySeconds). repeat=daily for 'every day', otherwise once. "
            + "Example: 'o 19 zgaś światło' -> triggerType=at, time=19:00, actions=[{deviceId: l1, on: false}].")
    public String scheduleAutomation(
            @ToolParam(description = "Short Polish description for the list, e.g. 'O 19:00 zgaś lampę główną'") String summary,
            @ToolParam(description = "at | in") String triggerType,
            @ToolParam(description = "HH:mm (24h) when triggerType=at, otherwise null", required = false) String time,
            @ToolParam(description = "Seconds when triggerType=in, otherwise null", required = false) Integer delaySeconds,
            @ToolParam(description = "once | daily", required = false) String repeat,
            @ToolParam(description = "What to do when it fires") List<ActionParam> actions,
            ToolContext toolContext
    ) {
        ClientSession session = session(toolContext);
        Automation a = new Automation();
        a.summary = summary;
        a.triggerType = triggerType;
        a.time = time;
        a.delaySeconds = delaySeconds;
        a.repeat = repeat;
        a.command = (String) toolContext.getContext().getOrDefault("command", "");
        a.source = (String) toolContext.getContext().getOrDefault("source", "ai");
        a.ownerName = session != null ? session.getUserName() : null;
        a.actions = new ArrayList<>();
        if (actions != null) {
            for (ActionParam p : actions) a.actions.add(new Automation.Action(p.deviceId(), p.on(), p.value()));
        }
        String error = automationService.create(a, session == null || session.isAdult());
        if (error != null) return "ERROR: " + error;
        return "OK: automation " + a.id + " scheduled, first run " + a.nextFire;
    }

    @Tool(description = "Lists active home automations (id, when, what).")
    public List<String> listAutomations() {
        return automationService.active().stream()
                .map(a -> a.id + " | " + a.summary + " | next: " + a.nextFire + " | " + a.repeat)
                .toList();
    }

    @Tool(description = "Cancels an active automation by id (get ids from listAutomations).")
    public String cancelAutomation(@ToolParam(description = "Automation id") String id) {
        return automationService.cancel(id) ? "OK: cancelled " + id : "ERROR: no active automation " + id;
    }

    @Tool(description = "Gets today's daily brief: weather, tasks for today and upcoming calendar events")
    public DailyBriefService.DailySummary getDailySummary(ToolContext toolContext) {
        DailyBriefService.DailySummary summary = dailyBriefService.getTodaySummary();
        ClientSession session = session(toolContext);
        if (session != null) {
            session.sendUiCard("DAILY_BRIEF", summary);
        }
        return summary;
    }

    private static ClientSession session(ToolContext toolContext) {
        if (toolContext == null) return null;
        Object sessionObj = toolContext.getContext().get("session");
        return sessionObj instanceof ClientSession s ? s : null;
    }
}
