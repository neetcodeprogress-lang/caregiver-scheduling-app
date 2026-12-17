package com.caregiver.aiservice.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Clock;
import java.time.ZoneId;

@Configuration
public class ClockConfig {

    // "Today" in the team's time zone. A bean so tests can use a fixed date.
    @Bean
    Clock clock(@Value("${ai.timezone}") String timezone) {
        return Clock.system(ZoneId.of(timezone));
    }
}
