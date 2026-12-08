package io.github.dorgyuk.omgo.auth.token;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.HexFormat;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;

import io.github.dorgyuk.omgo.global.exception.AppException;
import io.github.dorgyuk.omgo.global.exception.ErrorCode;
import io.github.dorgyuk.omgo.user.User;
import io.github.dorgyuk.omgo.user.UserRepository;
import jakarta.persistence.EntityManager;

@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import({RefreshTokenService.class, RefreshTokenServiceTest.FixedClockConfig.class})
class RefreshTokenServiceTest {

	// 발급 시각을 고정해 만료 시각을 정확히 비교한다.
	private static final Instant NOW = Instant.parse("2026-11-19T12:00:00Z");

	@TestConfiguration(proxyBeanMethods = false)
	static class FixedClockConfig {

		@Bean
		Clock clock() {
			return Clock.fixed(NOW, ZoneOffset.UTC);
		}
	}

	@Autowired
	private RefreshTokenService refreshTokenService;

	@Autowired
	private RefreshTokenRepository refreshTokenRepository;

	@Autowired
	private UserRepository userRepository;

	@Autowired
	private EntityManager entityManager;

	private User user;

	@BeforeEach
	void setUp() {
		String suffix = UUID.randomUUID().toString().substring(0, 6);
		user = userRepository.save(new User("rt" + suffix, "test-" + UUID.randomUUID()));
	}

	@Test
	void 발급한_토큰은_원문이_아닌_SHA256_해시로_저장된다() {
		String rawToken = refreshTokenService.issue(user);
		entityManager.flush();
		entityManager.clear();

		// 원문으로는 찾을 수 없고, 해시로만 찾을 수 있어야 한다.
		assertThat(refreshTokenRepository.findByTokenHash(rawToken)).isEmpty();
		RefreshToken saved = refreshTokenRepository.findByTokenHash(sha256Hex(rawToken)).orElseThrow();
		assertThat(saved.getUser().getId()).isEqualTo(user.getId());
	}

	@Test
	void 리프레시_토큰은_발급_시점부터_7일_뒤에_만료된다() {
		String rawToken = refreshTokenService.issue(user);
		entityManager.flush();
		entityManager.clear();

		RefreshToken saved = refreshTokenRepository.findByTokenHash(sha256Hex(rawToken)).orElseThrow();
		assertThat(saved.getExpiresAt()).isEqualTo(Instant.parse("2026-11-26T12:00:00Z"));
	}

	@Test
	void 발급할_때마다_다른_토큰이_발급된다() {
		String first = refreshTokenService.issue(user);
		String second = refreshTokenService.issue(user);

		assertThat(first).isNotBlank();
		assertThat(second).isNotBlank();
		assertThat(first).isNotEqualTo(second);
	}

	// ===== consume =====

	@Test
	void 유효한_토큰을_사용하면_토큰_소유자를_반환한다() {
		saveToken("valid-token", NOW.plus(Duration.ofDays(3)));

		User owner = refreshTokenService.consume("valid-token");

		assertThat(owner.getId()).isEqualTo(user.getId());
	}

	@Test
	void 사용한_토큰은_무효화되어_다시_사용할_수_없다() {
		saveToken("valid-token", NOW.plus(Duration.ofDays(3)));

		refreshTokenService.consume("valid-token");
		entityManager.flush();
		entityManager.clear();

		assertThat(refreshTokenRepository.findByTokenHash(sha256Hex("valid-token"))).isEmpty();
		assertThatThrownBy(() -> refreshTokenService.consume("valid-token"))
			.isInstanceOf(AppException.class)
			.extracting("errorCode")
			.isEqualTo(ErrorCode.INVALID_TOKEN);
	}

	@Test
	void 저장되지_않은_토큰이면_INVALID_TOKEN() {
		assertThatThrownBy(() -> refreshTokenService.consume("unknown-token"))
			.isInstanceOf(AppException.class)
			.extracting("errorCode")
			.isEqualTo(ErrorCode.INVALID_TOKEN);
	}

	@Test
	void 만료된_토큰이면_EXPIRED_TOKEN() {
		// 만료 시각과 현재 시각이 같으면 만료로 본다.
		saveToken("expired-token", NOW);

		assertThatThrownBy(() -> refreshTokenService.consume("expired-token"))
			.isInstanceOf(AppException.class)
			.extracting("errorCode")
			.isEqualTo(ErrorCode.EXPIRED_TOKEN);
	}

	// ===== revoke =====

	@Test
	void 유효한_토큰을_무효화하면_DB에서_삭제된다() {
		saveToken("valid-token", NOW.plus(Duration.ofDays(3)));

		refreshTokenService.revoke("valid-token");
		entityManager.flush();
		entityManager.clear();

		assertThat(refreshTokenRepository.findByTokenHash(sha256Hex("valid-token"))).isEmpty();
	}

	@Test
	void 만료된_토큰도_무효화하면_DB에서_삭제된다() {
		saveToken("expired-token", NOW);

		refreshTokenService.revoke("expired-token");
		entityManager.flush();
		entityManager.clear();

		assertThat(refreshTokenRepository.findByTokenHash(sha256Hex("expired-token"))).isEmpty();
	}

	@Test
	void 저장되지_않은_토큰을_무효화해도_예외가_발생하지_않는다() {
		assertThatCode(() -> refreshTokenService.revoke("unknown-token"))
			.doesNotThrowAnyException();
	}

	@Test
	void 토큰이_null이면_예외_없이_아무것도_하지_않는다() {
		saveToken("valid-token", NOW.plus(Duration.ofDays(3)));

		assertThatCode(() -> refreshTokenService.revoke(null))
			.doesNotThrowAnyException();
		entityManager.flush();
		entityManager.clear();

		assertThat(refreshTokenRepository.findByTokenHash(sha256Hex("valid-token"))).isPresent();
	}

	@Test
	void 무효화한_토큰만_삭제되고_같은_사용자의_다른_토큰은_유지된다() {
		// 로그아웃은 해당 로그인의 리프레시 토큰만 무효화한다.
		saveToken("logout-token", NOW.plus(Duration.ofDays(3)));
		saveToken("other-login-token", NOW.plus(Duration.ofDays(3)));

		refreshTokenService.revoke("logout-token");
		entityManager.flush();
		entityManager.clear();

		assertThat(refreshTokenRepository.findByTokenHash(sha256Hex("logout-token"))).isEmpty();
		assertThat(refreshTokenRepository.findByTokenHash(sha256Hex("other-login-token"))).isPresent();
	}

	// 원문을 알고 있는 토큰을 만료 시각을 지정해 저장한다.
	private void saveToken(String rawToken, Instant expiresAt) {
		refreshTokenRepository.save(new RefreshToken(user, sha256Hex(rawToken), expiresAt));
		entityManager.flush();
		entityManager.clear();
	}

	// 저장 형식: 원문 UTF-8 바이트의 SHA-256 다이제스트를 소문자 16진수(64자)로 표현한다.
	private static String sha256Hex(String value) {
		try {
			byte[] digest = MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8));
			return HexFormat.of().formatHex(digest);
		} catch (NoSuchAlgorithmException e) {
			throw new IllegalStateException(e);
		}
	}
}
