package io.github.dorgyuk.omgo.global.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.CorsRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * 프론트엔드 개발 서버에서 쿠키를 포함해 {@code /api/**}를 호출할 수 있도록 CORS를 설정한다.
 */
@Configuration
public class WebConfig implements WebMvcConfigurer {

	@Override
	public void addCorsMappings(CorsRegistry registry) {
		registry.addMapping("/api/**")
			.allowedOrigins("http://localhost:5173")
			.allowedMethods("GET", "POST")
			.allowedHeaders("*")
			.allowCredentials(true)
			.maxAge(3600);
	}
}
