package com.ssafy.etf.auth;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;

/**
 * 비밀번호 재설정 (MVP-A04). 링크가 무효일 때도 410으로 답하려고 증표는 여기서 검증하지 않는다.
 */
public record PasswordResetRequest(
	@Schema(description = "재설정 메일 링크의 token 쿼리 값") String token,
	@Schema(description = "8~64자(UTF-8 72바이트 이하), 영문과 숫자 각각 1자 이상, 특수문자 선택. 이메일과 다르게") @NotNull String newPassword) {

	@Override
	public String toString() {
		// 증표와 비밀번호 원문이 로그에 찍히지 않게 한다
		return "PasswordResetRequest[]";
	}
}
