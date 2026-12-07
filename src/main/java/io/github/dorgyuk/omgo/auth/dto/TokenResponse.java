package io.github.dorgyuk.omgo.auth.dto;

/**
 * 토큰 재발급 성공 응답 본문. 리프레시 토큰은 본문에 담지 않고 쿠키로 따로 전달한다.
 *
 * @param accessToken 새로 발급한 액세스 토큰(JWT)
 * @param tokenType 토큰 종류. 항상 "Bearer"
 * @param expiresIn 액세스 토큰 유효기간(초)
 */
// @formatter:off
public record TokenResponse(
	String accessToken,

	String tokenType,

	long expiresIn
) {}
// @formatter:on
