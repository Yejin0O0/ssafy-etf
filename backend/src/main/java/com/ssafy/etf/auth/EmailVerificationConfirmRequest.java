package com.ssafy.etf.auth;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * 이메일 인증 코드 확인 요청 (MVP-A01). 형식이 틀린 코드는 틀린 횟수로 세지 않고 400 {@code INVALID_INPUT}이다.
 */
public record EmailVerificationConfirmRequest(
	@Schema(example = "user@example.com") @NotBlank @Size(max = 320) String email,
	@Schema(description = "메일로 받은 6자리 숫자", example = "123456") @NotBlank @Pattern(regexp = "[0-9]{6}") String code) {

	@Override
	public String toString() {
		return "EmailVerificationConfirmRequest[email=" + email + "]";
	}
}
