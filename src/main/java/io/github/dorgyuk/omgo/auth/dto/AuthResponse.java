package io.github.dorgyuk.omgo.auth.dto;

/**
 * 가입·로그인 성공 응답 본문. 리프레시 토큰은 본문에 담지 않고 쿠키로 따로 전달한다.
 *
 * @param accessToken 액세스 토큰(JWT)
 * @param tokenType 토큰 종류. 항상 "Bearer"
 * @param expiresIn 액세스 토큰 유효기간(초)
 * @param user 인증된 사용자 정보
 */
// @formatter:off
public record AuthResponse(
	String accessToken,

	String tokenType,

	long expiresIn,

	UserInfo user
) {
	public record UserInfo(Long id, String nickname) {}
}
// @formatter:on
