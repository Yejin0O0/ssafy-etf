package com.ssafy.etf.member;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;

/**
 * 닉네임 변경 (MVP-A11). 규칙은 가입과 같다(MVP-A01).
 *
 * @param nickname 새 닉네임
 */
public record NicknameChangeRequest(
	@Schema(description = "2~10자 한글·영문·숫자. 다른 회원과 영문 대소문자 무시 중복 불가", example = "투자자1") @NotNull String nickname) {
}
