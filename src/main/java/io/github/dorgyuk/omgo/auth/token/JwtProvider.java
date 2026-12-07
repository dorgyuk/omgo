package io.github.dorgyuk.omgo.auth.token;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Date;

import javax.crypto.SecretKey;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;

/**
 * 액세스 토큰(JWT)을 발급하고 검증한다. 서명에는 {@code jwt.secret} 설정값을 사용한다.
 */
@Component
public class JwtProvider {
	public static final Duration ACCESS_TOKEN_VALIDITY = Duration.ofMinutes(15);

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
			.issuedAt(Date.from(now))
			.expiration(Date.from(expiresAt))
			.signWith(key)
			.compact();

	}

	/**
	 * 액세스 토큰의 서명과 만료를 검증하고 값을 읽는다.
	 *
	 * @param accessToken 검증할 JWT
	 * @return 토큰에서 읽은 사용자 ID와 만료 시각
	 * @throws io.jsonwebtoken.JwtException 서명이 틀리거나 만료됐거나 형식이 잘못된 경우
	 */
	public AccessTokenClaims parse(String accessToken) {
		Claims claims = Jwts.parser()
			.verifyWith(key)
			.clock(() -> Date.from(clock.instant()))
			.build()
			.parseSignedClaims(accessToken)
			.getPayload();

		return new AccessTokenClaims(Long.valueOf(claims.getSubject()), claims.getExpiration().toInstant());
	}
}
