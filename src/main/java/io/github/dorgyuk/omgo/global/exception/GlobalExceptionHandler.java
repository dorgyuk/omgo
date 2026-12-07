package io.github.dorgyuk.omgo.global.exception;

import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/**
 * 컨트롤러에서 발생한 예외를 공통 오류 응답({@link ErrorResponse})으로 바꾼다.
 */
@RestControllerAdvice
public class GlobalExceptionHandler {

	/**
	 * {@link AppException}의 오류 코드에 맞는 상태 코드와 문구로 응답한다.
	 */
	@ExceptionHandler(AppException.class)
	public ResponseEntity<ErrorResponse> handleAppException(
		AppException exception) {
		ErrorCode errorCode = exception.getErrorCode();

		ErrorResponse response = new ErrorResponse(
			errorCode,
			exception.getMessage());

		return ResponseEntity
			.status(errorCode.getStatus())
			.body(response);
	}

	/**
	 * 요청 본문 검증 실패를 {@code INVALID_REQUEST}로 응답한다. 문구는 첫 번째 필드 오류의 메시지를 사용한다.
	 */
	@ExceptionHandler(MethodArgumentNotValidException.class)
	public ResponseEntity<ErrorResponse> handleValidation(
		MethodArgumentNotValidException exception) {
		FieldError fieldError = exception.getBindingResult().getFieldError();
		String message = (fieldError != null)
			? fieldError.getDefaultMessage()
			: ErrorCode.INVALID_REQUEST.getMessage();

		ErrorCode errorCode = ErrorCode.INVALID_REQUEST;

		return ResponseEntity
			.status(errorCode.getStatus())
			.body(new ErrorResponse(errorCode, message));
	}

	/**
	 * 요청 본문을 읽을 수 없을 때(JSON 형식 오류 등) {@code INVALID_REQUEST}로 응답한다.
	 */
	@ExceptionHandler(HttpMessageNotReadableException.class)
	public ResponseEntity<ErrorResponse> handleNotReadable(
		HttpMessageNotReadableException exception) {
		ErrorCode errorCode = ErrorCode.INVALID_REQUEST;

		return ResponseEntity
			.status(errorCode.getStatus())
			.body(new ErrorResponse(errorCode, errorCode.getMessage()));
	}
}
