package io.github.dorgyuk.omgo.auth.google;

import java.time.Duration;

import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseCookie;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.CookieValue;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import io.github.dorgyuk.omgo.auth.AuthResult;
import io.github.dorgyuk.omgo.auth.dto.AuthResponse;
import io.github.dorgyuk.omgo.auth.dto.GoogleSignupRequest;
import io.github.dorgyuk.omgo.auth.token.JwtProvider;
import io.github.dorgyuk.omgo.auth.token.RefreshTokenService;
import io.github.dorgyuk.omgo.user.User;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

/**
 * Google 인증 HTTP API. 현재는 Google 인증을 통과한 신규 사용자의 가입 완료를 처리한다.
 *
 * <p>엔드포인트별 요청·응답 계약은 Notion 명세를 따른다.
 * 가입 완료 요청은 {@code signupToken} 쿠키로 Google 사용자를 식별하고,
 * 성공하면 리프레시 토큰을 {@code refreshToken} 쿠키로 전달하며 {@code signupToken} 쿠키를 삭제한다.
 */
@RestController
@RequestMapping("/api/auth/google")
@RequiredArgsConstructor
public class GoogleAuthController {

	private final JwtProvider jwtProvider;
	private final GoogleAuthService googleAuthService;

	@PostMapping("/signup")
	public ResponseEntity<AuthResponse> signup(@CookieValue(name = "signupToken", required = false) String signupToken,
		@Valid @RequestBody GoogleSignupRequest request) {
		String nickname = request.nickname();
		String googleId = jwtProvider.parseSignupToken(signupToken);

		AuthResult result = googleAuthService.signup(nickname, googleId);

		User user = result.user();
		AuthResponse.UserInfo userInfo = new AuthResponse.UserInfo(user.getId(), nickname);

		AuthResponse authResponse = new AuthResponse(result.accessToken(), "Bearer",
			JwtProvider.ACCESS_TOKEN_VALIDITY.toSeconds(), userInfo);

		ResponseCookie refreshCookie = ResponseCookie.from("refreshToken", result.refreshToken())
			.httpOnly(true)
			.secure(true)
			.sameSite("Lax")
			.path("/api/auth")
			.maxAge(RefreshTokenService.REFRESH_TOKEN_VALIDITY)
			.build();

		ResponseCookie signupCookie = ResponseCookie.from("signupToken", "")
			.httpOnly(true)
			.secure(true)
			.sameSite("Lax")
			.path("/api/auth")
			.maxAge(Duration.ZERO)
			.build();

		return ResponseEntity.status(HttpStatus.CREATED)
			.header(HttpHeaders.SET_COOKIE, refreshCookie.toString())
			.header(HttpHeaders.SET_COOKIE, signupCookie.toString())
			.body(authResponse);
	}
}
