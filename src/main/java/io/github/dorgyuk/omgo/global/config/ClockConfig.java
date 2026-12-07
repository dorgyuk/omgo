package io.github.dorgyuk.omgo.global.config;

import java.time.Clock;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * 현재 시각을 제공하는 {@link java.time.Clock} 빈을 UTC 기준으로 등록한다. 테스트에서는 고정 Clock으로 바꿔 쓴다.
 */
@Configuration
public class ClockConfig {

	@Bean
	public Clock clock() {
		return Clock.systemUTC();
	}

}
