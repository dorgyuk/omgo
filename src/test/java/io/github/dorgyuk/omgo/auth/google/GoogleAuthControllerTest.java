package io.github.dorgyuk.omgo.auth.google;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.cookie;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.ResultMatcher;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import io.github.dorgyuk.omgo.auth.AuthResult;
import io.github.dorgyuk.omgo.auth.token.JwtProvider;
import io.github.dorgyuk.omgo.global.config.ClockConfig;
import io.github.dorgyuk.omgo.global.exception.AppException;
import io.github.dorgyuk.omgo.global.exception.ErrorCode;
import io.github.dorgyuk.omgo.user.User;
import jakarta.servlet.http.Cookie;

// signupToken 검증은 실제 JwtProvider로 수행하고, 가입 처리만 서비스 mock으로 대신한다.
@WebMvcTest(GoogleAuthController.class)
@Import({JwtProvider.class, ClockConfig.class})
@TestPropertySource(properties = "jwt.secret=" + GoogleAuthControllerTest.SECRET)
class GoogleAuthControllerTest {

	static final String SECRET = "test-secret-key-for-google-auth-controller-0123456789";
	private static final String OTHER_SECRET = "other-secret-key-for-google-auth-controller-987654321";
	private static final String GOOGLE_ID = "109876543210987654321";
	private static final String NICKNAME = "구글유저";

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private JwtProvider jwtProvider;

	@MockitoBean
	private GoogleAuthService googleAuthService;

	// ===== 성공 =====

	@Test
	void 가입에_성공하면_201과_액세스_토큰_및_사용자_정보를_응답한다() throws Exception {
		given(googleAuthService.signup(NICKNAME, GOOGLE_ID)).willReturn(authResult());

		signup(validSignupToken(), NICKNAME)
			.andExpect(status().isCreated())
			.andExpect(jsonPath("$.accessToken").value("access-token"))
			.andExpect(jsonPath("$.tokenType").value("Bearer"))
			.andExpect(jsonPath("$.expiresIn").value(900))
			.andExpect(jsonPath("$.user.id").value(123))
			.andExpect(jsonPath("$.user.nickname").value(NICKNAME))
			// 리프레시 토큰은 쿠키로만 전달한다.
			.andExpect(jsonPath("$.refreshToken").doesNotExist());
	}

	@Test
	void 가입에_성공하면_signupToken의_Google_사용자_식별자로_가입을_처리한다() throws Exception {
		given(googleAuthService.signup(NICKNAME, GOOGLE_ID)).willReturn(authResult());

		signup(validSignupToken(), NICKNAME);

		then(googleAuthService).should().signup(NICKNAME, GOOGLE_ID);
	}

	@Test
	void 가입에_성공하면_리프레시_토큰을_쿠키로_전달한다() throws Exception {
		given(googleAuthService.signup(NICKNAME, GOOGLE_ID)).willReturn(authResult());

		signup(validSignupToken(), NICKNAME)
			.andExpectAll(refreshTokenCookie());
	}

	@Test
	void 가입에_성공하면_signupToken_쿠키를_삭제한다() throws Exception {
		given(googleAuthService.signup(NICKNAME, GOOGLE_ID)).willReturn(authResult());

		signup(validSignupToken(), NICKNAME)
			.andExpect(cookie().value("signupToken", ""))
			.andExpect(cookie().path("signupToken", "/api/auth"))
			.andExpect(cookie().maxAge("signupToken", 0));
	}

	// ===== signupToken 오류 =====

	@Test
	void signupToken_쿠키가_없으면_401_INVALID_TOKEN() throws Exception {
		mockMvc.perform(signupRequest(NICKNAME))
			.andExpect(status().isUnauthorized())
			.andExpect(jsonPath("$.errorCode").value("INVALID_TOKEN"));

		then(googleAuthService).shouldHaveNoInteractions();
	}

	@Test
	void signupToken이_만료됐으면_401_EXPIRED_TOKEN() throws Exception {
		Instant issuedAt = Instant.now().minus(JwtProvider.SIGNUP_TOKEN_VALIDITY).minus(Duration.ofMinutes(1));
		String expiredToken = new JwtProvider(SECRET, Clock.fixed(issuedAt, ZoneOffset.UTC))
			.createSignupToken(GOOGLE_ID);

		signup(expiredToken, NICKNAME)
			.andExpect(status().isUnauthorized())
			.andExpect(jsonPath("$.errorCode").value("EXPIRED_TOKEN"));

		then(googleAuthService).shouldHaveNoInteractions();
	}

	@Test
	void 다른_키로_서명한_signupToken이면_401_INVALID_TOKEN() throws Exception {
		String forgedToken = new JwtProvider(OTHER_SECRET, Clock.systemUTC()).createSignupToken(GOOGLE_ID);

		signup(forgedToken, NICKNAME)
			.andExpect(status().isUnauthorized())
			.andExpect(jsonPath("$.errorCode").value("INVALID_TOKEN"));

		then(googleAuthService).shouldHaveNoInteractions();
	}

	@Test
	void 액세스_토큰을_signupToken으로_보내면_401_INVALID_TOKEN() throws Exception {
		String accessToken = jwtProvider.createAccessToken(123L);

		signup(accessToken, NICKNAME)
			.andExpect(status().isUnauthorized())
			.andExpect(jsonPath("$.errorCode").value("INVALID_TOKEN"));

		then(googleAuthService).shouldHaveNoInteractions();
	}

	// ===== 요청 본문 오류 =====

	@Test
	void 닉네임_형식이_잘못되면_400_INVALID_REQUEST() throws Exception {
		signup(validSignupToken(), "닉 네임!")
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.errorCode").value("INVALID_REQUEST"));

		then(googleAuthService).shouldHaveNoInteractions();
	}

	// ===== 가입 규칙 위반 =====

	@Test
	void 이미_가입된_Google_계정이면_409_ACCOUNT_ALREADY_EXISTS() throws Exception {
		given(googleAuthService.signup(any(), any()))
			.willThrow(new AppException(ErrorCode.ACCOUNT_ALREADY_EXISTS));

		signup(validSignupToken(), NICKNAME)
			.andExpect(status().isConflict())
			.andExpect(jsonPath("$.errorCode").value("ACCOUNT_ALREADY_EXISTS"));
	}

	@Test
	void 닉네임이_중복되면_409_NICKNAME_ALREADY_EXISTS() throws Exception {
		given(googleAuthService.signup(any(), any()))
			.willThrow(new AppException(ErrorCode.NICKNAME_ALREADY_EXISTS));

		signup(validSignupToken(), NICKNAME)
			.andExpect(status().isConflict())
			.andExpect(jsonPath("$.errorCode").value("NICKNAME_ALREADY_EXISTS"));
	}

	// ===== helpers =====

	private String validSignupToken() {
		return jwtProvider.createSignupToken(GOOGLE_ID);
	}

	private ResultActions signup(String signupToken, String nickname) throws Exception {
		return mockMvc.perform(signupRequest(nickname)
			.cookie(new Cookie("signupToken", signupToken)));
	}

	private static MockHttpServletRequestBuilder signupRequest(String nickname) {
		String body = """
			{"nickname": "%s"}
			""".formatted(nickname);

		return post("/api/auth/google/signup")
			.contentType(MediaType.APPLICATION_JSON)
			.content(body);
	}

	private static AuthResult authResult() {
		User user = new User(NICKNAME, GOOGLE_ID);
		ReflectionTestUtils.setField(user, "id", 123L);
		return new AuthResult(user, "access-token", "refresh-token");
	}

	private static ResultMatcher[] refreshTokenCookie() {
		return new ResultMatcher[] {
			cookie().value("refreshToken", "refresh-token"),
			cookie().httpOnly("refreshToken", true),
			cookie().secure("refreshToken", true),
			cookie().sameSite("refreshToken", "Lax"),
			cookie().path("refreshToken", "/api/auth"),
			cookie().maxAge("refreshToken", 604800)};
	}
}
