package com.ssafy.etf.auth;

import com.ssafy.etf.global.validation.MaxCodePoints;
import com.ssafy.etf.member.PasswordRule;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;

/** 가입할 수 있었던 비밀번호를 길이로 거절하지 않도록 상한을 가입 규칙과 같은 코드 포인트로 센다. */
public record WithdrawalRequest(
	@Schema(description = "탈퇴할 이메일 계정의 현재 비밀번호", maxLength = MAX) @NotBlank @MaxCodePoints(MAX) String password) {
	/** 가입 비밀번호 최대 길이(코드 포인트). OpenAPI maxLength도 코드 포인트로 센다. */
	private static final int MAX = PasswordRule.MAX_LENGTH;

	@Override
	public String toString() {
		return "WithdrawalRequest[redacted]";
	}
}
