package com.ssafy.etf.auth;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * 인증 코드를 보냈다. 화면은 코드 유효 시간과 다시 보내기까지 남은 시간을 보여준다.
 */
public record EmailVerificationSentResponse(
	@Schema(description = "코드가 유효한 초", example = "600") long expiresInSeconds,
	@Schema(description = "다시 보낼 수 있을 때까지의 초", example = "60") long resendAfterSeconds) {

	static EmailVerificationSentResponse now() {
		return new EmailVerificationSentResponse(EmailVerificationService.CODE_TTL.toSeconds(),
			EmailVerificationService.RESEND_INTERVAL.toSeconds());
	}
}
