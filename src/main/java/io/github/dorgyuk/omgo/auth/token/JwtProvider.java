package io.github.dorgyuk.omgo.auth.token;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Date;

import javax.crypto.SecretKey;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import io.github.dorgyuk.omgo.global.exception.AppException;
import io.github.dorgyuk.omgo.global.exception.ErrorCode;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.ExpiredJwtException;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;

/**
 * 액세스 토큰(JWT)을 발급하고 검증한다. 서명에는 {@code jwt.secret} 설정값을 사용한다.
 */
@Component
public class JwtProvider {
	public static final Duration ACCESS_TOKEN_VALIDITY = Duration.ofMinutes(15);
	public static final Duration SIGNUP_TOKEN_VALIDITY = Duration.ofMinutes(10);

	private final SecretKey key;
	private final Clock clock;

	public JwtProvider(@Value("${jwt.secret}") String secret, Clock clock) {
		this.key = Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8));
		this.clock = clock;
	}

	/**
	 * 발급 시점부터 15분간 유효한 액세스 토큰을 발급한다.
	 *
	 * @param userId 토큰 주인의 사용자 ID. JWT {@code sub}에 담는다.
	 * @return 서명한 JWT
	 */
	public String createAccessToken(Long userId) {
		Instant now = clock.instant();
		Instant expiresAt = now.plus(ACCESS_TOKEN_VALIDITY);

		return Jwts.builder()
			.subject(userId.toString())
			.claim("purpose", "access")
			.issuedAt(Date.from(now))
			.expiration(Date.from(expiresAt))
			.signWith(key)
			.compact();

	}

	/**
	 * 액세스 토큰의 서명·만료·용도를 검증하고 값을 읽는다.
	 * 용도({@code purpose})가 액세스 토큰이 아닌 JWT는 같은 키로 서명됐더라도 거부한다.
	 *
	 * @param accessToken 검증할 JWT
	 * @return 토큰에서 읽은 사용자 ID와 만료 시각
	 * @throws AppException 만료됐으면 {@link ErrorCode#EXPIRED_TOKEN},
	 *         토큰이 없거나 서명·용도·형식이 잘못됐으면 {@link ErrorCode#INVALID_TOKEN}
	 */
	public AccessTokenClaims parse(String accessToken) {
		try {
			Claims claims = Jwts.parser()
				.verifyWith(key)
				.clock(() -> Date.from(clock.instant()))
				.require("purpose", "access")
				.build()
				.parseSignedClaims(accessToken)
				.getPayload();

			return new AccessTokenClaims(Long.valueOf(claims.getSubject()), claims.getExpiration().toInstant());
		} catch (ExpiredJwtException e) {
			throw new AppException(ErrorCode.EXPIRED_TOKEN);
		} catch (JwtException | IllegalArgumentException e) {
			throw new AppException(ErrorCode.INVALID_TOKEN);
		}
	}

	/**
	 * Google 인증을 통과한 신규 사용자가 닉네임을 정해 가입을 완료할 때까지 쓰는 signupToken을 발급한다.
	 * 발급 시점부터 10분간 유효하며, 용도({@code purpose})로 액세스 토큰과 구분한다.
	 *
	 * @param googleId Google 인증으로 확인한 사용자 식별자. JWT {@code sub}에 담는다.
	 * @return 서명한 JWT
	 */
	public String createSignupToken(String googleId) {
		Instant now = clock.instant();
		Instant expiresAt = now.plus(SIGNUP_TOKEN_VALIDITY);

		return Jwts.builder()
			.subject(googleId)
			.claim("purpose", "google_signup")
			.issuedAt(Date.from(now))
			.expiration(Date.from(expiresAt))
			.signWith(key)
			.compact();
	}

	/**
	 * signupToken의 서명·만료·용도를 검증하고 Google 사용자 식별자를 읽는다.
	 * 용도({@code purpose})가 Google 가입이 아닌 JWT는 같은 키로 서명됐더라도 거부한다.
	 *
	 * @param signupToken 검증할 JWT
	 * @return 토큰에 담긴 Google 사용자 식별자
	 * @throws AppException 만료됐으면 {@link ErrorCode#EXPIRED_TOKEN},
	 *         토큰이 없거나 서명·용도·형식이 잘못됐으면 {@link ErrorCode#INVALID_TOKEN}
	 */
	public String parseSignupToken(String signupToken) {
		try {
			Claims claims = Jwts.parser()
				.verifyWith(key)
				.clock(() -> Date.from(clock.instant()))
				.require("purpose", "google_signup")
				.build()
				.parseSignedClaims(signupToken)
				.getPayload();

			return claims.getSubject();
		} catch (ExpiredJwtException e) {
			throw new AppException(ErrorCode.EXPIRED_TOKEN);
		} catch (JwtException | IllegalArgumentException e) {
			throw new AppException(ErrorCode.INVALID_TOKEN);
		}
	}
}
