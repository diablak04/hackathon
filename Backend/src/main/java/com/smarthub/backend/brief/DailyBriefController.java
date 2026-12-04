package com.smarthub.backend.brief;

import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/brief")
@RequiredArgsConstructor
public class DailyBriefController {

    private final DailyBriefService dailyBriefService;

    @GetMapping("/today")
    public DailyBriefService.DailySummary getToday() {
        return dailyBriefService.getTodaySummary();
    }
}
