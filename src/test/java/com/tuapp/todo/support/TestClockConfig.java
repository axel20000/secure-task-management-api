package com.tuapp.todo.support;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;

import java.time.Instant;
import java.time.ZoneId;

/**
 * Adds a controllable clock next to the application's real one.
 * @Primary makes every injection point that asks for a Clock receive this one,
 * but only in tests that @Import this class.
 */
@TestConfiguration
public class TestClockConfig {

	@Bean
	@Primary
	public MutableClock testClock() {
		return new MutableClock(Instant.now(), ZoneId.systemDefault());
	}

}
