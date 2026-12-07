package com.ssafy.etf.member;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * 내 정보 (MVP-A05).
 *
 * @param nickname 닉네임
 * @param loginType 로그인 방식
 * @param email 이메일 계정의 이메일. 카카오 계정이면 {@code null}
 */
public record MyInfoResponse(
	@Schema(example = "투자자") String nickname,
	LoginType loginType,
	@Schema(nullable = true, description = "이메일 계정만 있다. 카카오 계정이면 null", example = "user@example.com") String email) {

	static MyInfoResponse from(MyInfo info) {
		return new MyInfoResponse(info.nickname(), info.loginType(), info.email());
	}
}
