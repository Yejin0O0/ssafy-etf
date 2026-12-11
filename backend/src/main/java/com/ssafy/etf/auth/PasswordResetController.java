package com.ssafy.etf.auth;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;

/**
 * 비밀번호 찾기 (MVP-A04). 로그인 없이 부른다.
 */
@Tag(name = "auth")
@RestController
public class PasswordResetController {

	private final PasswordResetService passwordResetService;

	public PasswordResetController(PasswordResetService passwordResetService) {
		this.passwordResetService = passwordResetService;
	}

	@Operation(summary = "비밀번호 재설정 메일 요청", description = "이메일 계정이 있으면 재설정 링크(30분, 1회용)를 메일로 보낸다. "
		+ "새 링크 메일 발송에 성공하면 이전 링크는 무효다. 발송 실패 시 이전 미사용 링크는 원래 만료 시각까지 유지한다. "
		+ "가입 여부를 드러내지 않도록 가입하지 않은 이메일, 카카오 회원, "
		+ "1분 안의 재요청(메일을 보내지 않음), 메일 발송 실패도 같은 202로 답한다.")
	@ApiResponse(responseCode = "202", description = "받음(보냈는지는 알리지 않는다)")
	@ApiResponse(responseCode = "400", description = "INVALID_INPUT(이메일 형식)")
	@PostMapping("/api/v1/auth/password-reset-requests")
	@ResponseStatus(HttpStatus.ACCEPTED)
	public void requestPasswordReset(
		@Valid
		@RequestBody
		PasswordResetRequestRequest request) {
		passwordResetService.request(request.email());
	}

	@Operation(summary = "비밀번호 재설정", description = "링크의 증표로 비밀번호를 바꾼다. 그 계정의 모든 로그인 묶음을 끝내 "
		+ "기존 Access·Refresh를 거부하고, 로그인 잠금을 푼다. 로그인시키지 않는다.")
	@ApiResponse(responseCode = "204", description = "바꿈")
	@ApiResponse(responseCode = "400", description = "INVALID_INPUT(새 비밀번호가 규칙에 맞지 않음, 링크는 그대로 쓸 수 있음)")
	@ApiResponse(responseCode = "410", description = "AUTH_PASSWORD_RESET_EXPIRED(30분 지남, 이미 씀, 새 요청으로 무효, "
		+ "없는 링크. 이유를 구분하지 않는다)")
	@PostMapping("/api/v1/auth/password-resets")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	public void resetPassword(
		@Valid
		@RequestBody
		PasswordResetRequest request) {
		passwordResetService.reset(request.token(), request.newPassword());
	}
}
