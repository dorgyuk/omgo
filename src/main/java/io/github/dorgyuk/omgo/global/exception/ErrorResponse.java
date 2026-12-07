package io.github.dorgyuk.omgo.global.exception;

/**
 * 공통 오류 응답 본문.
 *
 * @param errorCode 오류 코드. 프론트엔드는 이 값으로 처리 방식을 구분한다.
 * @param message 사용자에게 보여줄 오류 문구
 */
public record ErrorResponse(
	ErrorCode errorCode,
	String message) {
}
