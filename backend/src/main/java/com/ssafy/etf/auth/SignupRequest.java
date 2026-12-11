package com.ssafy.etf.auth;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotNull;

/**
 * 이메일 회원가입 요청 (MVP-A01). 이메일은 받지 않고 인증 증표에 묶인 이메일로 가입한다.
 * 증표가 없을 때도 410으로 답하려고 증표는 여기서 검증하지 않는다. 필수 동의는 하나라도 빠지면 400이다.
 */
public record SignupRequest(
	@Schema(description = "이메일 인증 코드 확인에서 받은 인증 증표") String verificationProof,
	@Schema(description = "8~64자(UTF-8 72바이트 이하), 영문과 숫자 각각 1자 이상, 특수문자 선택. 이메일과 다르게") @NotNull String password,
	@Schema(description = "2~10자 한글·영문·숫자", example = "투자자1") @NotNull String nickname,
	@Schema(description = "이용약관 동의(필수)") @NotNull @AssertTrue Boolean agreedToTerms,
	@Schema(description = "개인정보 수집·이용 동의(필수)") @NotNull @AssertTrue Boolean agreedToPrivacy,
	@Schema(description = "만 14세 이상 확인(필수)") @NotNull @AssertTrue Boolean agreedToAge14) {

	EmailSignup toSignup() {
		return new EmailSignup(verificationProof, password, nickname);
	}

	@Override
	public String toString() {
		// 증표와 비밀번호 원문이 로그에 찍히지 않게 한다
		return "SignupRequest[nickname=" + nickname + "]";
	}
}
