package io.github.dorgyuk.omgo.auth.token;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;

import org.junit.jupiter.api.Test;

import io.github.dorgyuk.omgo.global.exception.AppException;
import io.github.dorgyuk.omgo.global.exception.ErrorCode;

class JwtProviderTest {

	// HS256은 32바이트(256비트) 이상의 키가 필요하다.
	private static final String SECRET = "test-secret-key-for-omgo-jwt-provider-0123456789";
	private static final String OTHER_SECRET = "other-secret-key-for-omgo-jwt-provider-987654321";

	// Google sub는 long 범위를 넘는 21자리 숫자 문자열이다.
	private static final String GOOGLE_ID = "109876543210987654321";

	// 발급·검증 시각을 고정해 테스트 결과가 실행 시점에 따라 달라지지 않게 한다.
	private static final Instant NOW = Instant.parse("2026-11-18T12:00:00Z");
	private final Clock clock = Clock.fixed(NOW, ZoneOffset.UTC);

	private final JwtProvider jwtProvider = new JwtProvider(SECRET, clock);

	@Test
	void 발급한_액세스_토큰에서_사용자_ID를_읽을_수_있다() {
		String token = jwtProvider.createAccessToken(123L);

		AccessTokenClaims claims = jwtProvider.parse(token);

		assertThat(claims.userId()).isEqualTo(123L);
	}

	@Test
	void 액세스_토큰은_발급_시점부터_15분_뒤에_만료된다() {
		String token = jwtProvider.createAccessToken(123L);

		AccessTokenClaims claims = jwtProvider.parse(token);

		assertThat(claims.expiresAt()).isEqualTo(Instant.parse("2026-11-18T12:15:00Z"));
	}

	@Test
	void 만료된_액세스_토큰은_EXPIRED_TOKEN으로_거부한다() {
		String token = jwtProvider.createAccessToken(123L);

		JwtProvider afterExpiry = providerAt(NOW.plusSeconds(15 * 60 + 1));

		assertThatThrownBy(() -> afterExpiry.parse(token))
			.isInstanceOf(AppException.class)
			.extracting("errorCode")
			.isEqualTo(ErrorCode.EXPIRED_TOKEN);
	}

	@Test
	void 다른_키로_서명한_액세스_토큰은_INVALID_TOKEN으로_거부한다() {
		String token = new JwtProvider(OTHER_SECRET, clock).createAccessToken(123L);

		assertThatThrownBy(() -> jwtProvider.parse(token))
			.isInstanceOf(AppException.class)
			.extracting("errorCode")
			.isEqualTo(ErrorCode.INVALID_TOKEN);
	}

	@Test
	void signupToken을_액세스_토큰으로_검증하면_INVALID_TOKEN으로_거부한다() {
		String signupToken = jwtProvider.createSignupToken(GOOGLE_ID);

		assertThatThrownBy(() -> jwtProvider.parse(signupToken))
			.isInstanceOf(AppException.class)
			.extracting("errorCode")
			.isEqualTo(ErrorCode.INVALID_TOKEN);
	}

	@Test
	void 액세스_토큰이_없으면_INVALID_TOKEN으로_거부한다() {
		assertThatThrownBy(() -> jwtProvider.parse(null))
			.isInstanceOf(AppException.class)
			.extracting("errorCode")
			.isEqualTo(ErrorCode.INVALID_TOKEN);
	}

	@Test
	void 발급한_signupToken에서_Google_사용자_식별자를_읽을_수_있다() {
		String token = jwtProvider.createSignupToken(GOOGLE_ID);

		String googleId = jwtProvider.parseSignupToken(token);

		assertThat(googleId).isEqualTo(GOOGLE_ID);
	}

	@Test
	void signupToken은_발급_시점부터_10분이_지나기_전까지_유효하다() {
		String token = jwtProvider.createSignupToken(GOOGLE_ID);

		JwtProvider beforeExpiry = providerAt(NOW.plusSeconds(10 * 60 - 1));

		assertThat(beforeExpiry.parseSignupToken(token)).isEqualTo(GOOGLE_ID);
	}

	@Test
	void signupToken은_발급_시점부터_10분이_지나면_EXPIRED_TOKEN으로_거부한다() {
		String token = jwtProvider.createSignupToken(GOOGLE_ID);

		JwtProvider afterExpiry = providerAt(NOW.plusSeconds(10 * 60 + 1));

		assertThatThrownBy(() -> afterExpiry.parseSignupToken(token))
			.isInstanceOf(AppException.class)
			.extracting("errorCode")
			.isEqualTo(ErrorCode.EXPIRED_TOKEN);
	}

	@Test
	void 다른_키로_서명한_signupToken은_INVALID_TOKEN으로_거부한다() {
		String token = new JwtProvider(OTHER_SECRET, clock).createSignupToken(GOOGLE_ID);

		assertThatThrownBy(() -> jwtProvider.parseSignupToken(token))
			.isInstanceOf(AppException.class)
			.extracting("errorCode")
			.isEqualTo(ErrorCode.INVALID_TOKEN);
	}

	@Test
	void 액세스_토큰을_signupToken으로_검증하면_INVALID_TOKEN으로_거부한다() {
		String accessToken = jwtProvider.createAccessToken(123L);

		assertThatThrownBy(() -> jwtProvider.parseSignupToken(accessToken))
			.isInstanceOf(AppException.class)
			.extracting("errorCode")
			.isEqualTo(ErrorCode.INVALID_TOKEN);
	}

	@Test
	void 형식이_잘못된_signupToken은_INVALID_TOKEN으로_거부한다() {
		assertThatThrownBy(() -> jwtProvider.parseSignupToken("not-a-jwt"))
			.isInstanceOf(AppException.class)
			.extracting("errorCode")
			.isEqualTo(ErrorCode.INVALID_TOKEN);
	}

	@Test
	void signupToken이_없으면_INVALID_TOKEN으로_거부한다() {
		assertThatThrownBy(() -> jwtProvider.parseSignupToken(null))
			.isInstanceOf(AppException.class)
			.extracting("errorCode")
			.isEqualTo(ErrorCode.INVALID_TOKEN);
	}

	private JwtProvider providerAt(Instant instant) {
		return new JwtProvider(SECRET, Clock.fixed(instant, ZoneOffset.UTC));
	}
}
