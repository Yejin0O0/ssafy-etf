package com.ssafy.etf.auth;

import com.ssafy.etf.global.validation.MaxCodePoints;
import com.ssafy.etf.member.PasswordRule;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;

/** 가입할 수 있었던 비밀번호를 길이로 거절하지 않도록 상한을 가입 규칙과 같은 코드 포인트로 센다. */
public record WithdrawalRequest(
	@Schema(description = "탈퇴할 이메일 계정의 현재 비밀번호. 최대 64자(코드 포인트)") @NotBlank
	@MaxCodePoints(PasswordRule.MAX_LENGTH) String password) {
	@Override
	public String toString() {
		return "WithdrawalRequest[redacted]";
	}
}
