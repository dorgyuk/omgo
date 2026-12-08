package io.github.dorgyuk.omgo.auth.token;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;

import org.springframework.stereotype.Service;

import io.github.dorgyuk.omgo.global.exception.AppException;
import io.github.dorgyuk.omgo.global.exception.ErrorCode;
import io.github.dorgyuk.omgo.user.User;
import lombok.RequiredArgsConstructor;

/**
 * 리프레시 토큰의 발급, 사용(검증·무효화), 로그아웃 시 무효화를 담당한다.
 */
@Service
@RequiredArgsConstructor
public class RefreshTokenService {

	public static final Duration REFRESH_TOKEN_VALIDITY = Duration.ofDays(7);

	private final RefreshTokenRepository refreshTokenRepository;
	private final Clock clock;
	private final SecureRandom random = new SecureRandom();

	/**
	 * 발급 시점부터 7일간 유효한 리프레시 토큰을 발급한다. DB에는 원문 대신 SHA-256 해시를 저장한다.
	 *
	 * @param user 토큰 소유자
	 * @return 리프레시 토큰 원문. 쿠키로 전달한다.
	 */
	public String issue(User user) {

		byte[] bytes = new byte[32];
		random.nextBytes(bytes);

		String rawToken = Base64.getUrlEncoder()
			.withoutPadding()
			.encodeToString(bytes);

		String tokenHash = hash(rawToken);
		Instant expiresAt = clock.instant().plus(REFRESH_TOKEN_VALIDITY);

		refreshTokenRepository.save(new RefreshToken(user, tokenHash, expiresAt));
		return rawToken;
	}

	/**
	 * 리프레시 토큰을 검증한 뒤 DB에서 삭제해 다시 사용할 수 없게 하고, 토큰 소유자를 반환한다.
	 *
	 * @param token 리프레시 토큰 원문
	 * @return 토큰 소유자
	 * @throws io.github.dorgyuk.omgo.global.exception.AppException 저장되지 않은 토큰이면 {@code INVALID_TOKEN},
	 *                                                              만료된 토큰이면 {@code EXPIRED_TOKEN}
	 */
	public User consume(String token) {
		String tokenHash = hash(token);

		// DB에서 토큰해시 확인
		RefreshToken refreshToken = refreshTokenRepository.findByTokenHash(tokenHash)
			.orElseThrow(() -> new AppException(ErrorCode.INVALID_TOKEN));

		// 토큰 만료시각 확인
		Instant now = clock.instant();
		if (!now.isBefore(refreshToken.getExpiresAt())) {
			throw new AppException(ErrorCode.EXPIRED_TOKEN);
		}

		User user = refreshToken.getUser();

		// 기존 토큰 db에서 삭제
		refreshTokenRepository.delete(refreshToken);

		return user;
	}

	/**
	 * 리프레시 토큰을 DB에서 삭제해 무효화한다. 만료된 토큰도 삭제한다.
	 * 토큰이 {@code null}이거나 저장되지 않은 토큰이면 예외 없이 아무것도 하지 않는다.
	 *
	 * @param token 리프레시 토큰 원문. 쿠키가 없으면 {@code null}
	 */
	public void revoke(String token) {
		if (token == null) {
			return;
		}
		refreshTokenRepository.findByTokenHash(hash(token))
			.ifPresent(refreshTokenRepository::delete);
	}

	private String hash(String token) {
		try {
			MessageDigest md = MessageDigest.getInstance("SHA-256");

			byte[] hash = md.digest(token.getBytes(StandardCharsets.UTF_8));

			return HexFormat.of().formatHex(hash);
		} catch (NoSuchAlgorithmException e) {
			throw new IllegalStateException("sha-256을 사용할 수 없습니다.", e);
		}
	}
}
