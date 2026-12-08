package io.github.dorgyuk.omgo.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.context.annotation.Import;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.TestPropertySource;

import io.github.dorgyuk.omgo.auth.token.JwtProvider;
import io.github.dorgyuk.omgo.auth.token.RefreshTokenRepository;
import io.github.dorgyuk.omgo.auth.token.RefreshTokenService;
import io.github.dorgyuk.omgo.global.config.ClockConfig;
import io.github.dorgyuk.omgo.global.config.PasswordEncoderConfig;
import io.github.dorgyuk.omgo.global.exception.AppException;
import io.github.dorgyuk.omgo.global.exception.ErrorCode;
import io.github.dorgyuk.omgo.user.User;
import io.github.dorgyuk.omgo.user.UserRepository;
import jakarta.persistence.EntityManager;

@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import({AuthService.class, JwtProvider.class, RefreshTokenService.class, ClockConfig.class,
	PasswordEncoderConfig.class})
@TestPropertySource(properties = "jwt.secret=test-secret-key-for-auth-service-test-0123456789")
class AuthServiceTest {

	private static final String PASSWORD = "password123";

	@Autowired
	private AuthService authService;

	@Autowired
	private UserRepository userRepository;

	@Autowired
	private RefreshTokenRepository refreshTokenRepository;

	@Autowired
	private PasswordEncoder passwordEncoder;

	@Autowired
	private JwtProvider jwtProvider;

	@Autowired
	private EntityManager entityManager;

	// ===== signup =====

	@Test
	void 가입하면_비밀번호를_해싱해_사용자를_저장한다() {
		String email = uniqueEmail();
		String nickname = uniqueNickname();

		AuthResult result = authService.signup(email, PASSWORD, nickname);
		entityManager.flush();
		entityManager.clear();

		User saved = userRepository.findById(result.user().getId()).orElseThrow();
		assertThat(saved.getEmail()).isEqualTo(email);
		assertThat(saved.getNickname()).isEqualTo(nickname);
		assertThat(saved.getPasswordHash()).isNotEqualTo(PASSWORD);
		assertThat(passwordEncoder.matches(PASSWORD, saved.getPasswordHash())).isTrue();
	}

	@Test
	void 가입하면_가입한_사용자의_토큰을_발급한다() {
		AuthResult result = authService.signup(uniqueEmail(), PASSWORD, uniqueNickname());
		entityManager.flush();

		assertIssuedFor(result, result.user().getId());
	}

	@Test
	void 대소문자만_다른_이메일로_가입하면_EMAIL_ALREADY_EXISTS() {
		String email = uniqueEmail();
		authService.signup(email, PASSWORD, uniqueNickname());

		assertThatThrownBy(() -> authService.signup(email.toUpperCase(), PASSWORD, uniqueNickname()))
			.isInstanceOf(AppException.class)
			.extracting("errorCode")
			.isEqualTo(ErrorCode.EMAIL_ALREADY_EXISTS);
	}

	@Test
	void 대소문자만_다른_닉네임으로_가입하면_NICKNAME_ALREADY_EXISTS() {
		String nickname = uniqueNickname();
		authService.signup(uniqueEmail(), PASSWORD, nickname);

		assertThatThrownBy(() -> authService.signup(uniqueEmail(), PASSWORD, nickname.toUpperCase()))
			.isInstanceOf(AppException.class)
			.extracting("errorCode")
			.isEqualTo(ErrorCode.NICKNAME_ALREADY_EXISTS);
	}

	// ===== login =====

	@Test
	void 올바른_이메일과_비밀번호로_로그인하면_해당_사용자의_토큰을_발급한다() {
		String email = uniqueEmail();
		Long userId = authService.signup(email, PASSWORD, uniqueNickname()).user().getId();
		entityManager.flush();
		entityManager.clear();

		AuthResult result = authService.login(email, PASSWORD);
		entityManager.flush();

		assertThat(result.user().getId()).isEqualTo(userId);
		assertIssuedFor(result, userId);
	}

	@Test
	void 이메일은_대소문자를_구분하지_않고_로그인한다() {
		String email = uniqueEmail();
		Long userId = authService.signup(email, PASSWORD, uniqueNickname()).user().getId();

		AuthResult result = authService.login(email.toUpperCase(), PASSWORD);

		assertThat(result.user().getId()).isEqualTo(userId);
	}

	@Test
	void 비밀번호가_틀리면_INVALID_CREDENTIALS() {
		String email = uniqueEmail();
		authService.signup(email, PASSWORD, uniqueNickname());

		assertThatThrownBy(() -> authService.login(email, "wrong" + PASSWORD))
			.isInstanceOf(AppException.class)
			.extracting("errorCode")
			.isEqualTo(ErrorCode.INVALID_CREDENTIALS);
	}

	@Test
	void 가입하지_않은_이메일이면_INVALID_CREDENTIALS() {
		// 이메일 존재 여부가 드러나지 않도록 비밀번호 불일치와 같은 오류를 반환한다.
		assertThatThrownBy(() -> authService.login(uniqueEmail(), PASSWORD))
			.isInstanceOf(AppException.class)
			.extracting("errorCode")
			.isEqualTo(ErrorCode.INVALID_CREDENTIALS);
	}

	// ===== refresh =====

	@Test
	void 리프레시_토큰으로_재발급하면_같은_사용자의_새_토큰을_발급한다() {
		AuthResult signedUp = authService.signup(uniqueEmail(), PASSWORD, uniqueNickname());
		Long userId = signedUp.user().getId();
		entityManager.flush();
		entityManager.clear();

		AuthResult result = authService.refresh(signedUp.refreshToken());
		entityManager.flush();

		assertThat(result.user().getId()).isEqualTo(userId);
		assertThat(result.refreshToken()).isNotEqualTo(signedUp.refreshToken());
		assertIssuedFor(result, userId);
	}

	@Test
	void 재발급에_사용한_리프레시_토큰으로_다시_재발급하면_INVALID_TOKEN() {
		AuthResult signedUp = authService.signup(uniqueEmail(), PASSWORD, uniqueNickname());
		authService.refresh(signedUp.refreshToken());
		entityManager.flush();
		entityManager.clear();

		assertThatThrownBy(() -> authService.refresh(signedUp.refreshToken()))
			.isInstanceOf(AppException.class)
			.extracting("errorCode")
			.isEqualTo(ErrorCode.INVALID_TOKEN);
	}

	@Test
	void 리프레시_토큰이_없거나_비어_있으면_INVALID_TOKEN() {
		for (String token : new String[] {null, "", " "}) {
			assertThatThrownBy(() -> authService.refresh(token))
				.isInstanceOf(AppException.class)
				.extracting("errorCode")
				.isEqualTo(ErrorCode.INVALID_TOKEN);
		}
	}

	// ===== logout =====

	@Test
	void 로그아웃한_리프레시_토큰으로_재발급하면_INVALID_TOKEN() {
		AuthResult signedUp = authService.signup(uniqueEmail(), PASSWORD, uniqueNickname());
		authService.logout(signedUp.refreshToken());
		entityManager.flush();
		entityManager.clear();

		assertThatThrownBy(() -> authService.refresh(signedUp.refreshToken()))
			.isInstanceOf(AppException.class)
			.extracting("errorCode")
			.isEqualTo(ErrorCode.INVALID_TOKEN);
	}

	@Test
	void 리프레시_토큰_없이_로그아웃해도_예외가_발생하지_않는다() {
		assertThatCode(() -> authService.logout(null))
			.doesNotThrowAnyException();
	}

	// ===== helpers =====

	private void assertIssuedFor(AuthResult result, Long userId) {
		assertThat(jwtProvider.parse(result.accessToken()).userId()).isEqualTo(userId);
		assertThat(result.refreshToken()).isNotBlank();
		assertThat(refreshTokenRepository.findAll())
			.anyMatch(token -> token.getUser().getId().equals(userId));
	}

	private static String uniqueEmail() {
		return "auth-" + UUID.randomUUID().toString().substring(0, 8) + "@example.com";
	}

	private static String uniqueNickname() {
		return "u" + UUID.randomUUID().toString().replace("-", "").substring(0, 10);
	}
}
