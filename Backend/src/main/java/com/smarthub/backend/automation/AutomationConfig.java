package com.smarthub.backend.automation;

import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

/** Wlacza @Scheduled dla harmonogramu automatyzacji (AutomationService.tick co 0,5 s). */
@Configuration
@EnableScheduling
public class AutomationConfig {
}
