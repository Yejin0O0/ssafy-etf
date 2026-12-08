package com.ssafy.etf.auth;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record WithdrawalRequest(
	@Schema(description = "탈퇴할 이메일 계정의 현재 비밀번호") @NotBlank @Size(max = 64) String password) {
	@Override
	public String toString() {
		return "WithdrawalRequest[redacted]";
	}
}
