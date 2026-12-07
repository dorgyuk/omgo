package io.github.dorgyuk.omgo.auth.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;

/**
 * 이메일·비밀번호 로그인 요청 본문.
 *
 * @param email 가입한 이메일
 * @param password 비밀번호 원문
 */
// @formatter:off
public record LoginRequest(
	@NotBlank(message = "이메일을 입력해주세요.")
	@Email(message = "올바른 이메일 형식을 입력해주세요.")
	String email,

	@NotBlank(message = "비밀번호를 입력해주세요.")
	String password
) {}
// @formatter:on
