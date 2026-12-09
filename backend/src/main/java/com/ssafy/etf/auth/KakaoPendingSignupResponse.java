package com.ssafy.etf.auth;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * 가입을 기다리는 카카오 인증 (MVP-A01). 카카오 회원번호는 주지 않는다.
 */
public record KakaoPendingSignupResponse(
	@Schema(description = "가입 요청에 그대로 보낼 번호", requiredMode = Schema.RequiredMode.REQUIRED) String signupAttemptId) {
}
