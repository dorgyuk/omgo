package io.github.dorgyuk.omgo.auth.token;

import java.time.Instant;

/**
 * 검증을 통과한 액세스 토큰에서 읽은 값.
 *
 * @param userId 토큰 주인의 사용자 ID(JWT {@code sub})
 * @param expiresAt 토큰 만료 시각
 */
// @formatter:off
public record AccessTokenClaims(
	Long userId,

	Instant expiresAt
) {}
// @formatter:on
