package com.ssafy.etf.auth;

import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;

/**
 * 이메일 가입의 이메일 인증 코드 발송·확인 (MVP-A01). 로그인 없이 부른다.
 */
@Tag(name = "auth")
@RestController
public class EmailVerificationController {

	private final EmailVerificationService emailVerificationService;

	public EmailVerificationController(EmailVerificationService emailVerificationService) {
		this.emailVerificationService = emailVerificationService;
	}

	@Operation(summary = "이메일 인증 코드 발송", description = "6자리 숫자 코드를 메일로 보낸다. 코드는 10분 유효하고, "
		+ "새로 보내면 이전 코드와 인증 증표는 무효다. 같은 이메일은 1분 뒤에 다시 보낼 수 있다.")
	@ApiResponse(responseCode = "200", description = "보냄")
	@ApiResponse(responseCode = "400", description = "INVALID_INPUT(이메일 형식)")
	@ApiResponse(responseCode = "409", description = "MEMBER_EMAIL_DUPLICATED(이미 가입한 이메일, 메일을 보내지 않음)")
	@ApiResponse(responseCode = "429", description = "TOO_MANY_REQUESTS(1분 안에 다시 보냄). "
		+ "남은 초는 본문 retryAfterSeconds와 Retry-After 헤더")
	@ApiResponse(responseCode = "502", description = "EXTERNAL_SERVICE_ERROR(메일 발송 실패, 바로 다시 보낼 수 있음)")
	@PostMapping("/api/v1/auth/email-verifications")
	public EmailVerificationSentResponse send(
		@Valid
		@RequestBody
		EmailVerificationRequest request) {
		emailVerificationService.send(request.email());
		return EmailVerificationSentResponse.now();
	}

	@Operation(summary = "이메일 인증 코드 확인", description = "코드가 맞으면 가입에 쓸 인증 증표를 준다. "
		+ "5번 틀리면 코드가 무효다.")
	@ApiResponse(responseCode = "200", description = "확인. 인증 증표(30분, 1회용)를 준다")
	@ApiResponse(responseCode = "400", description = "AUTH_VERIFICATION_CODE_MISMATCH(남은 횟수는 본문 remainingAttempts), "
		+ "INVALID_INPUT(6자리 숫자가 아님)")
	@ApiResponse(responseCode = "410", description = "AUTH_VERIFICATION_CODE_EXPIRED(10분 지남, 5번 틀림, "
		+ "새 코드로 바뀜, 이미 확인함)")
	@PostMapping("/api/v1/auth/email-verifications/confirm")
	public VerificationProofResponse confirm(
		@Valid
		@RequestBody
		EmailVerificationConfirmRequest request) {
		return new VerificationProofResponse(emailVerificationService.confirm(request.email(), request.code()));
	}
}
