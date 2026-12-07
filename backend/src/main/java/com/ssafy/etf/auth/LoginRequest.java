package com.ssafy.etf.auth;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * 이메일 로그인 요청 (MVP-A02). 이메일은 서버가 정규화한다.
 */
public record LoginRequest(
	@Schema(example = "user@example.com") @NotBlank @Size(max = 320) String email,
	@NotBlank String password) {

	@Override
	public String toString() {
		return "LoginRequest[email=" + email + "]";
	}
}
