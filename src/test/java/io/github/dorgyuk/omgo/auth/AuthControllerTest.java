package io.github.dorgyuk.omgo.auth;

import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.cookie;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.ResultMatcher;

import io.github.dorgyuk.omgo.global.exception.AppException;
import io.github.dorgyuk.omgo.global.exception.ErrorCode;
import io.github.dorgyuk.omgo.user.User;
import jakarta.servlet.http.Cookie;

@WebMvcTest(AuthController.class)
class AuthControllerTest {

	private static final String EMAIL = "user@example.com";
	private static final String PASSWORD = "password123";
	private static final String NICKNAME = "오목유저";

	@Autowired
	private MockMvc mockMvc;

	@MockitoBean
	private AuthService authService;

	// ===== signup =====

	@Test
	void 가입에_성공하면_201과_액세스_토큰_및_사용자_정보를_응답한다() throws Exception {
		given(authService.signup(EMAIL, PASSWORD, NICKNAME)).willReturn(authResult());

		signup()
			.andExpect(status().isCreated())
			.andExpectAll(authResponseBody());
	}

	@Test
	void 가입에_성공하면_리프레시_토큰을_쿠키로_전달한다() throws Exception {
		given(authService.signup(EMAIL, PASSWORD, NICKNAME)).willReturn(authResult());

		signup()
			.andExpectAll(refreshTokenCookie());
	}

	// ===== login =====

	@Test
	void 로그인에_성공하면_200과_액세스_토큰_및_사용자_정보를_응답한다() throws Exception {
		given(authService.login(EMAIL, PASSWORD)).willReturn(authResult());

		login(EMAIL, PASSWORD)
			.andExpect(status().isOk())
			.andExpectAll(authResponseBody());
	}

	@Test
	void 로그인에_성공하면_리프레시_토큰을_쿠키로_전달한다() throws Exception {
		given(authService.login(EMAIL, PASSWORD)).willReturn(authResult());

		login(EMAIL, PASSWORD)
			.andExpectAll(refreshTokenCookie());
	}

	@Test
	void 이메일_또는_비밀번호가_틀리면_401과_INVALID_CREDENTIALS로_응답한다() throws Exception {
		given(authService.login(EMAIL, PASSWORD))
			.willThrow(new AppException(ErrorCode.INVALID_CREDENTIALS));

		login(EMAIL, PASSWORD)
			.andExpect(status().isUnauthorized())
			.andExpect(jsonPath("$.errorCode").value("INVALID_CREDENTIALS"))
			.andExpect(jsonPath("$.message").value("이메일 또는 비밀번호가 일치하지 않습니다."))
			.andExpect(cookie().doesNotExist("refreshToken"));
	}

	@Test
	void 로그인_비밀번호가_비어_있으면_400과_INVALID_REQUEST로_응답한다() throws Exception {
		login(EMAIL, "")
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.errorCode").value("INVALID_REQUEST"))
			.andExpect(jsonPath("$.message").value("비밀번호를 입력해주세요."));
	}

	// ===== refresh =====

	@Test
	void 재발급에_성공하면_200과_액세스_토큰을_응답한다() throws Exception {
		given(authService.refresh("old-refresh-token")).willReturn(authResult());

		refresh("old-refresh-token")
			.andExpect(status().isOk())
			.andExpectAll(
				jsonPath("$.accessToken").value("access-token"),
				jsonPath("$.tokenType").value("Bearer"),
				jsonPath("$.expiresIn").value(900),
				// 재발급 응답에는 사용자 정보와 리프레시 토큰을 담지 않는다.
				jsonPath("$.user").doesNotExist(),
				jsonPath("$.refreshToken").doesNotExist());
	}

	@Test
	void 재발급에_성공하면_새_리프레시_토큰을_쿠키로_전달한다() throws Exception {
		given(authService.refresh("old-refresh-token")).willReturn(authResult());

		refresh("old-refresh-token")
			.andExpectAll(refreshTokenCookie());
	}

	@Test
	void 리프레시_토큰_쿠키가_없으면_401과_INVALID_TOKEN으로_응답한다() throws Exception {
		given(authService.refresh(null)).willThrow(new AppException(ErrorCode.INVALID_TOKEN));

		mockMvc.perform(post("/api/auth/refresh"))
			.andExpect(status().isUnauthorized())
			.andExpect(jsonPath("$.errorCode").value("INVALID_TOKEN"))
			.andExpect(jsonPath("$.message").value("유효하지 않은 토큰입니다."))
			.andExpect(cookie().doesNotExist("refreshToken"));
	}

	@Test
	void 리프레시_토큰이_만료됐으면_401과_EXPIRED_TOKEN으로_응답한다() throws Exception {
		given(authService.refresh("expired-token"))
			.willThrow(new AppException(ErrorCode.EXPIRED_TOKEN));

		refresh("expired-token")
			.andExpect(status().isUnauthorized())
			.andExpect(jsonPath("$.errorCode").value("EXPIRED_TOKEN"))
			.andExpect(jsonPath("$.message").value("만료된 토큰입니다."))
			.andExpect(cookie().doesNotExist("refreshToken"));
	}

	// ===== logout =====

	@Test
	void 로그아웃하면_204와_빈_본문으로_응답한다() throws Exception {
		logout("refresh-token")
			.andExpect(status().isNoContent())
			.andExpect(content().string(""));
	}

	@Test
	void 로그아웃하면_리프레시_토큰_쿠키를_삭제한다() throws Exception {
		logout("refresh-token")
			.andExpectAll(clearedRefreshTokenCookie());
	}

	@Test
	void 로그아웃하면_쿠키의_리프레시_토큰으로_로그아웃을_처리한다() throws Exception {
		logout("refresh-token");

		then(authService).should().logout("refresh-token");
	}

	@Test
	void 리프레시_토큰_쿠키가_없어도_204와_쿠키_삭제로_응답한다() throws Exception {
		mockMvc.perform(post("/api/auth/logout"))
			.andExpect(status().isNoContent())
			.andExpectAll(clearedRefreshTokenCookie());

		then(authService).should().logout(null);
	}

	// ===== helpers =====

	private ResultActions logout(String refreshToken) throws Exception {
		return mockMvc.perform(post("/api/auth/logout")
			.cookie(new Cookie("refreshToken", refreshToken)));
	}

	private ResultActions refresh(String refreshToken) throws Exception {
		return mockMvc.perform(post("/api/auth/refresh")
			.cookie(new Cookie("refreshToken", refreshToken)));
	}

	private ResultActions signup() throws Exception {
		String body = """
			{"email": "%s", "password": "%s", "nickname": "%s"}
			""".formatted(EMAIL, PASSWORD, NICKNAME);

		return mockMvc.perform(post("/api/auth/signup")
			.contentType(MediaType.APPLICATION_JSON)
			.content(body));
	}

	private ResultActions login(String email, String password) throws Exception {
		String body = """
			{"email": "%s", "password": "%s"}
			""".formatted(email, password);

		return mockMvc.perform(post("/api/auth/login")
			.contentType(MediaType.APPLICATION_JSON)
			.content(body));
	}

	private static AuthResult authResult() {
		User user = new User(EMAIL, "password-hash", NICKNAME);
		ReflectionTestUtils.setField(user, "id", 123L);
		return new AuthResult(user, "access-token", "refresh-token");
	}

	private static ResultMatcher[] authResponseBody() {
		return new ResultMatcher[] {
			jsonPath("$.accessToken").value("access-token"),
			jsonPath("$.tokenType").value("Bearer"),
			jsonPath("$.expiresIn").value(900),
			jsonPath("$.user.id").value(123),
			jsonPath("$.user.nickname").value(NICKNAME),
			// 리프레시 토큰은 쿠키로만 전달한다.
			jsonPath("$.refreshToken").doesNotExist()};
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

	private static ResultMatcher[] clearedRefreshTokenCookie() {
		return new ResultMatcher[] {
			cookie().value("refreshToken", ""),
			cookie().httpOnly("refreshToken", true),
			cookie().secure("refreshToken", true),
			cookie().sameSite("refreshToken", "Lax"),
			cookie().path("refreshToken", "/api/auth"),
			cookie().maxAge("refreshToken", 0)};
	}
}
