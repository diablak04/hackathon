package com.smarthub.backend.household;

import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Clock;

@Configuration
public class HouseholdConfig {

    /** Zegar wstrzykiwany do sprawdzania godzin (np. limit telewizji) - w testach podmieniany. */
    @Bean
    @ConditionalOnMissingBean
    public Clock clock() {
        return Clock.systemDefaultZone();
    }
}
