package com.smarthub.backend.ai;

import com.smarthub.backend.brief.DailyBriefService;
import com.smarthub.backend.music.RadioService;
import com.smarthub.backend.music.RadioState;
import com.smarthub.backend.smarthome.SmartHomeService;
import com.smarthub.backend.tasks.TaskDto;
import com.smarthub.backend.tasks.TaskService;
import com.smarthub.backend.tv.TvService;
import com.smarthub.backend.tv.TvState;
import com.smarthub.backend.ws.ClientSession;
import lombok.RequiredArgsConstructor;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.stereotype.Component;

import java.util.List;

@Component
@RequiredArgsConstructor
public class AssistantTools {

    private final SmartHomeService smartHomeService;
    private final DailyBriefService dailyBriefService;
    private final RadioService radioService;
    private final TvService tvService;
    private final TaskService taskService;

    @Tool(description = "Controls a smart home device such as lights, blinds or thermostat")
    public String controlDevice(
            @ToolParam(description = "Device name, e.g. main light") String deviceName,
            @ToolParam(description = "Action: turn_on, turn_off, set_temperature") String action,
            @ToolParam(description = "Optional parameter value, e.g. 21") String value,
            ToolContext toolContext
    ) {
        String room = (String) toolContext.getContext().getOrDefault("room", "default");
        SmartHomeService.DeviceResult result = smartHomeService.execute(room, deviceName, action, value);

        Object sessionObj = toolContext.getContext().get("session");
        if (sessionObj instanceof ClientSession session) {
            session.sendUiCard("DEVICE_STATUS", result);
        }
        return "Executed " + action + " on " + deviceName + " in " + room;
    }

    @Tool(description = "Gets daily brief: weather, tasks for today and upcoming calendar events")
    public DailyBriefService.DailySummary getDailySummary(ToolContext toolContext) {
        DailyBriefService.DailySummary summary = dailyBriefService.getTodaySummary();
        Object sessionObj = toolContext.getContext().get("session");
        if (sessionObj instanceof ClientSession session) {
            session.sendUiCard("DAILY_BRIEF", summary);
        }
        return summary;
    }

    @Tool(description = "Plays comfy ambient/lofi/holiday radio station by mood: morning, rainy, christmas, lofi")
    public String playComfyRadio(
            @ToolParam(description = "Mood: morning, rainy, christmas, lofi") String mood
    ) {
        RadioState state = radioService.playByMood(mood);
        return "Playing " + (state.currentStation() != null ? state.currentStation().name() : mood);
    }

    @Tool(description = "Stops currently playing radio music")
    public String stopRadio() {
        radioService.stop();
        return "Radio stopped";
    }

    @Tool(description = "Turns on a live TV channel by name or category")
    public String watchTvChannel(
            @ToolParam(description = "Channel name or category") String channelOrCategory
    ) {
        TvState state = tvService.watch(channelOrCategory);
        return "Watching " + state.currentChannel().name();
    }

    @Tool(description = "Stops live TV playback")
    public String stopTv() {
        tvService.stop();
        return "TV stopped";
    }

    @Tool(description = "Adds a new household task for today")
    public TaskDto addTask(
            @ToolParam(description = "Task description") String title,
            @ToolParam(description = "Household member: Wszyscy, Michał, Ania") String owner,
            @ToolParam(description = "Time label, e.g. Rano, Do 18:00, Wieczór") String timeLabel
    ) {
        return taskService.addTask(title, owner, timeLabel);
    }

    @Tool(description = "Marks an existing pending task as completed by matching title")
    public String completeTask(@ToolParam(description = "Part of task title") String titleQuery) {
        return taskService.completeByQuery(titleQuery)
                .map(t -> "Completed task: " + t.title())
                .orElse("No matching open task found");
    }

    @Tool(description = "Lists all household tasks for today")
    public List<TaskDto> listTasks() {
        return taskService.getAllTasks();
    }
}
