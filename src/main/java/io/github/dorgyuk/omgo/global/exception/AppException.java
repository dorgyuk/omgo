package io.github.dorgyuk.omgo.global.exception;

import lombok.Getter;

/**
 * {@link ErrorCode}를 담아 던지는 애플리케이션 공통 예외. {@link GlobalExceptionHandler}가 오류 응답으로 바꾼다.
 */
@Getter
public class AppException extends RuntimeException {

	private final ErrorCode errorCode;

	public AppException(ErrorCode errorCode) {
		super(errorCode.getMessage());
		this.errorCode = errorCode;
	}
}
