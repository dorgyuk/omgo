package io.github.dorgyuk.omgo.auth.google;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.TestPropertySource;

import io.github.dorgyuk.omgo.auth.AuthResult;
import io.github.dorgyuk.omgo.auth.token.JwtProvider;
import io.github.dorgyuk.omgo.auth.token.RefreshTokenRepository;
import io.github.dorgyuk.omgo.auth.token.RefreshTokenService;
import io.github.dorgyuk.omgo.global.config.ClockConfig;
import io.github.dorgyuk.omgo.global.exception.AppException;
import io.github.dorgyuk.omgo.global.exception.ErrorCode;
import io.github.dorgyuk.omgo.user.User;
import io.github.dorgyuk.omgo.user.UserRepository;
import jakarta.persistence.EntityManager;

@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import({GoogleAuthService.class, JwtProvider.class, RefreshTokenService.class, ClockConfig.class})
@TestPropertySource(properties = "jwt.secret=test-secret-key-for-google-auth-service-test-0123456789")
class GoogleAuthServiceTest {

	@Autowired
	private GoogleAuthService googleAuthService;

	@Autowired
	private UserRepository userRepository;

	@Autowired
	private RefreshTokenRepository refreshTokenRepository;

	@Autowired
	private JwtProvider jwtProvider;

	@Autowired
	private EntityManager entityManager;

	@Test
	void 가입하면_Google_사용자_식별자와_닉네임으로_사용자를_저장한다() {
		String googleId = uniqueGoogleId();
		String nickname = uniqueNickname();

		AuthResult result = googleAuthService.signup(nickname, googleId);
		entityManager.flush();
		entityManager.clear();

		User saved = userRepository.findById(result.user().getId()).orElseThrow();
		assertThat(saved.getGoogleId()).isEqualTo(googleId);
		assertThat(saved.getNickname()).isEqualTo(nickname);
		assertThat(saved.getEmail()).isNull();
		assertThat(saved.getPasswordHash()).isNull();
	}

	@Test
	void 가입하면_가입한_사용자의_액세스_토큰과_리프레시_토큰을_발급한다() {
		AuthResult result = googleAuthService.signup(uniqueNickname(), uniqueGoogleId());
		entityManager.flush();

		Long userId = result.user().getId();
		assertThat(jwtProvider.parse(result.accessToken()).userId()).isEqualTo(userId);
		assertThat(result.refreshToken()).isNotBlank();
		assertThat(refreshTokenRepository.findAll())
			.anyMatch(token -> token.getUser().getId().equals(userId));
	}

	@Test
	void 이미_가입된_Google_계정이면_ACCOUNT_ALREADY_EXISTS() {
		String googleId = uniqueGoogleId();
		googleAuthService.signup(uniqueNickname(), googleId);
		entityManager.flush();

		assertThatThrownBy(() -> googleAuthService.signup(uniqueNickname(), googleId))
			.isInstanceOf(AppException.class)
			.extracting("errorCode")
			.isEqualTo(ErrorCode.ACCOUNT_ALREADY_EXISTS);
	}

	@Test
	void 대소문자만_다른_닉네임이_있으면_NICKNAME_ALREADY_EXISTS() {
		String nickname = uniqueNickname();
		googleAuthService.signup(nickname, uniqueGoogleId());
		entityManager.flush();

		assertThatThrownBy(() -> googleAuthService.signup(nickname.toUpperCase(), uniqueGoogleId()))
			.isInstanceOf(AppException.class)
			.extracting("errorCode")
			.isEqualTo(ErrorCode.NICKNAME_ALREADY_EXISTS);
	}

	// Google sub처럼 long 범위를 넘는 21자리 숫자 문자열을 만든다.
	private static String uniqueGoogleId() {
		long random = Math.abs(UUID.randomUUID().getMostSignificantBits() % 100_000_000_000L);
		return "1" + "%020d".formatted(random);
	}

	private static String uniqueNickname() {
		return "g" + UUID.randomUUID().toString().replace("-", "").substring(0, 10);
	}
}
