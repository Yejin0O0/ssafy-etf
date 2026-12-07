package com.ssafy.etf.auth;

import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;

/**
 * 이메일 회원가입 (MVP-A01). 로그인 없이 부른다.
 */
@Tag(name = "auth")
@RestController
public class SignupController {

	private final SignupService signupService;

	public SignupController(SignupService signupService) {
		this.signupService = signupService;
	}

	@Operation(summary = "이메일 회원가입", description = "인증 증표에 묶인 이메일로 계정을 만들고 바로 로그인 상태로 만든다. "
		+ "Access(본문)와 Refresh(쿠키)를 준다. 가입이 실패하면 30분 안에 같은 증표로 다시 가입할 수 있다.")
	@ApiResponse(responseCode = "201", description = "가입 성공. Set-Cookie로 Refresh를 준다")
	@ApiResponse(responseCode = "400", description = "INVALID_INPUT(필수 동의 누락, 비밀번호·닉네임 규칙 위반)")
	@ApiResponse(responseCode = "409", description = "MEMBER_NICKNAME_DUPLICATED(이미 쓰는 닉네임), "
		+ "MEMBER_EMAIL_DUPLICATED(이미 가입한 이메일)")
	@ApiResponse(responseCode = "410", description = "AUTH_VERIFICATION_PROOF_EXPIRED(증표 없음, 만료, 사용됨, 새 코드로 무효)")
	@PostMapping("/api/v1/auth/signup")
	public ResponseEntity<AccessTokenResponse> signup(
		@Valid
		@RequestBody
		SignupRequest request) {
		LoginTokens tokens = signupService.signup(request.toSignup());
		return ResponseEntity.status(HttpStatus.CREATED)
			.header(HttpHeaders.SET_COOKIE, RefreshTokenCookie.of(tokens.refreshToken()).toString())
			.body(new AccessTokenResponse(tokens.accessToken()));
	}
}
