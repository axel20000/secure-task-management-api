package com.tuapp.todo.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Clock;

@Configuration
public class ClockConfig {

    /**
     * The single source of "now" for the application's own logic (token lifetimes).
     * Injecting it, instead of calling Instant.now() / LocalDateTime.now() directly,
     * lets tests replace it with a controllable clock.
     * systemDefaultZone() keeps the exact behaviour the code had with LocalDateTime.now()
     * @return
     */
    @Bean
    public Clock clock() {
        return Clock.systemDefaultZone();
    }


}