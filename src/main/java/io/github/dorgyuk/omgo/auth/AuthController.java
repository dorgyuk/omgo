package io.github.dorgyuk.omgo.auth;

import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseCookie;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.CookieValue;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import io.github.dorgyuk.omgo.auth.dto.AuthResponse;
import io.github.dorgyuk.omgo.auth.dto.LoginRequest;
import io.github.dorgyuk.omgo.auth.dto.SignupRequest;
import io.github.dorgyuk.omgo.auth.dto.TokenResponse;
import io.github.dorgyuk.omgo.auth.token.JwtProvider;
import io.github.dorgyuk.omgo.auth.token.RefreshTokenService;
import io.github.dorgyuk.omgo.user.User;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

/**
 * 이메일·비밀번호 가입, 로그인, 토큰 재발급 HTTP API.
 *
 * <p>엔드포인트별 요청·응답 계약은 Notion 명세를 따른다.
 * 리프레시 토큰은 응답 본문이 아니라 {@code refreshToken} 쿠키로 전달한다.
 */
@RestController
@RequestMapping("/api/auth")
@RequiredArgsConstructor
public class AuthController {

	private final AuthService authService;

	@PostMapping("/signup")
	public ResponseEntity<AuthResponse> signup(@Valid @RequestBody SignupRequest request) {
		AuthResult result = authService.signup(request.email(), request.password(), request.nickname());

		return toAuthResponse(HttpStatus.CREATED, result);
	}

	@PostMapping("/login")
	public ResponseEntity<AuthResponse> login(@Valid @RequestBody LoginRequest request) {
		AuthResult result = authService.login(request.email(), request.password());

		return toAuthResponse(HttpStatus.OK, result);
	}

	@PostMapping("/refresh")
	public ResponseEntity<TokenResponse> refresh(
		@CookieValue(name = "refreshToken", required = false) String usedToken) {
		AuthResult result = authService.refresh(usedToken);
		String accessToken = result.accessToken();
		String refreshToken = result.refreshToken();
		long expiresIn = JwtProvider.ACCESS_TOKEN_VALIDITY.toSeconds();

		ResponseCookie cookie = ResponseCookie.from("refreshToken", refreshToken)
			.httpOnly(true)
			.secure(true)
			.sameSite("Lax")
			.path("/api/auth")
			.maxAge(RefreshTokenService.REFRESH_TOKEN_VALIDITY)
			.build();

		TokenResponse tokenResponse = new TokenResponse(accessToken, "Bearer", expiresIn);

		return ResponseEntity.status(HttpStatus.OK)
			.header(HttpHeaders.SET_COOKIE, cookie.toString())
			.body(tokenResponse);
	}

	private ResponseEntity<AuthResponse> toAuthResponse(HttpStatus status, AuthResult result) {
		User user = result.user();
		String accessToken = result.accessToken();
		String refreshToken = result.refreshToken();

		ResponseCookie cookie = ResponseCookie.from("refreshToken", refreshToken)
			.httpOnly(true)
			.secure(true)
			.sameSite("Lax")
			.path("/api/auth")
			.maxAge(RefreshTokenService.REFRESH_TOKEN_VALIDITY)
			.build();

		AuthResponse.UserInfo userInfo = new AuthResponse.UserInfo(user.getId(), user.getNickname());
		AuthResponse authResponse = new AuthResponse(accessToken, "Bearer",
			JwtProvider.ACCESS_TOKEN_VALIDITY.toSeconds(), userInfo);

		return ResponseEntity.status(status)
			.header(HttpHeaders.SET_COOKIE, cookie.toString())
			.body(authResponse);
	}
}
