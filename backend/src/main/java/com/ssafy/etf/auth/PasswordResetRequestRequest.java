package com.ssafy.etf.auth;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * 비밀번호 재설정 메일 요청 (MVP-A04). 이메일은 서버가 정규화한다.
 */
public record PasswordResetRequestRequest(
	@Schema(example = "user@example.com") @NotBlank @Email @Size(max = 320) String email) {
}
