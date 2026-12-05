package com.smarthub.backend.brief;

import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.util.List;

/**
 * Aggregates weather, tasks and calendar events for the daily briefing dashboard.
 */
@Service
public class DailyBriefService {

    public record WeatherSnapshot(double tempCelsius, String condition, String advice) {
    }

    public record TaskItem(String id, String title, boolean completed) {
    }

    public record CalendarEventItem(String time, String title) {
    }

    public record DailySummary(
            LocalDate date,
            WeatherSnapshot weather,
            List<TaskItem> tasks,
            List<CalendarEventItem> events
    ) {
    }

    @Cacheable("dailyBrief")
    public DailySummary getTodaySummary() {
        // TODO: Integrate Open-Meteo / IMGW, Todoist/Google Tasks and CalDAV/iCal4j
        return new DailySummary(
                LocalDate.now(),
                new WeatherSnapshot(14.5, "Partly cloudy", "Light jacket recommended"),
                List.of(
                        new TaskItem("1", "Review smart home hub architecture", false),
                        new TaskItem("2", "Connect Home Assistant WebSocket adapter", false)
                ),
                List.of(
                        new CalendarEventItem("10:00", "Daily sync")
                )
        );
    }
}
