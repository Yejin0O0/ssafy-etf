package com.ssafy.etf.auth;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotNull;

/**
 * 카카오 회원가입 요청 (MVP-A01). 카카오 회원번호는 받지 않고 가입용 쿠키에서만 읽는다.
 */
public record KakaoSignupRequest(
	@Schema(description = "가입 대기 확인에서 받은 번호") @NotNull String signupAttemptId,
	@Schema(description = "2~10자 한글·영문·숫자", example = "투자자1") @NotNull String nickname,
	@Schema(description = "이용약관 동의(필수)") @NotNull @AssertTrue Boolean agreedToTerms,
	@Schema(description = "개인정보 수집·이용 동의(필수)") @NotNull @AssertTrue Boolean agreedToPrivacy,
	@Schema(description = "만 14세 이상 확인(필수)") @NotNull @AssertTrue Boolean agreedToAge14) {
}
