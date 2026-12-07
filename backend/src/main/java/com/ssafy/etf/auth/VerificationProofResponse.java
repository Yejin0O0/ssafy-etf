package com.ssafy.etf.auth;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * @param verificationProof 인증 증표. 이메일 가입 요청에 싣는다
 */
public record VerificationProofResponse(
	@Schema(description = "인증 증표. 30분 동안 한 번 가입에 쓸 수 있다") String verificationProof) {
}
