package com.ssafy.etf.auth;

import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.ssafy.etf.global.exception.BusinessException;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;

/**
 * 카카오 회원가입 (MVP-A01). 카카오 인증을 마친 처음 사용자가 가입용 쿠키를 들고 로그인 없이 부른다.
 */
@Tag(name = "auth")
@RestController
public class KakaoSignupController {

	private static final String SIGNUP = "/api/v1/auth/kakao/signup";

	private final SignupService signupService;
	private final KakaoSignupCookie signupCookie;

	KakaoSignupController(SignupService signupService, KakaoSignupCookie signupCookie) {
		this.signupService = signupService;
		this.signupCookie = signupCookie;
	}

	@Operation(summary = "카카오 가입 대기 확인", description = "가입용 쿠키와 콜백의 시도 번호가 일치하고 아직 유효한지 본다. 동의 화면에 들어올 때 부른다.")
	@ApiResponse(responseCode = "200", description = "가입할 수 있다")
	@ApiResponse(responseCode = "410", description = "AUTH_KAKAO_SIGNUP_EXPIRED(쿠키 없음, 만료). 카카오 로그인부터 다시 한다")
	@GetMapping(SIGNUP)
	public KakaoPendingSignupResponse checkPendingSignup(
		@Parameter(hidden = true)
		HttpServletRequest request,
		@RequestParam(required = false)
		String attemptId) {
		KakaoSignupCookie.Pending pending = requirePending(request, attemptId);
		if (attemptId == null || !attemptId.equals(pending.attemptId())) {
			throw expired();
		}
		return new KakaoPendingSignupResponse(pending.attemptId());
	}

	@Operation(summary = "카카오 회원가입", description = "가입용 쿠키의 카카오 회원번호로 계정을 만들고 바로 로그인 상태로 만든다. "
		+ "Access(본문)와 Refresh(쿠키)를 주고 가입용 쿠키를 지운다.")
	@ApiResponse(responseCode = "201", description = "가입 성공. Set-Cookie로 Refresh를 준다")
	@ApiResponse(responseCode = "400", description = "INVALID_INPUT(필수 동의 누락, 닉네임 규칙 위반)")
	@ApiResponse(responseCode = "409", description = "MEMBER_NICKNAME_DUPLICATED(이미 쓰는 닉네임), "
		+ "MEMBER_KAKAO_ACCOUNT_DUPLICATED(이미 가입한 카카오 계정)")
	@ApiResponse(responseCode = "410", description = "AUTH_KAKAO_SIGNUP_EXPIRED(쿠키 없음, 만료, 다른 카카오 인증으로 바뀜)")
	@PostMapping(SIGNUP)
	public ResponseEntity<AccessTokenResponse> signup(
		@Parameter(hidden = true)
		HttpServletRequest servletRequest,
		@Valid
		@RequestBody
		KakaoSignupRequest request) {
		KakaoSignupCookie.Pending pending = requirePending(servletRequest, request.signupAttemptId());
		// 동의 화면을 연 뒤 다른 카카오 인증이 쿠키를 바꿨으면, 그 계정에 이 동의를 적용하지 않는다
		if (!pending.attemptId().equals(request.signupAttemptId())) {
			throw expired();
		}
		LoginTokens tokens = signupService.signupWithKakao(pending.kakaoUserId(), request.nickname());
		return ResponseEntity.status(HttpStatus.CREATED)
			.header(HttpHeaders.SET_COOKIE, RefreshTokenCookie.of(tokens.refreshToken()).toString())
			.header(HttpHeaders.SET_COOKIE, signupCookie.expired(pending.attemptId()).toString())
			.body(new AccessTokenResponse(tokens.accessToken()));
	}

	private KakaoSignupCookie.Pending requirePending(HttpServletRequest request, String attemptId) {
		if (!KakaoLoginCookie.validAttemptId(attemptId)) {
			throw expired();
		}
		if (request.getCookies() != null) {
			for (Cookie cookie : request.getCookies()) {
				if (KakaoSignupCookie.name(attemptId).equals(cookie.getName())) {
					return signupCookie.pending(cookie.getValue())
						.filter(pending -> attemptId.equals(pending.attemptId()))
						.orElseThrow(KakaoSignupController::expired);
				}
			}
		}
		throw expired();
	}

	private static BusinessException expired() {
		return new BusinessException(AuthErrorCode.AUTH_KAKAO_SIGNUP_EXPIRED, "카카오 로그인부터 다시 해 주세요.");
	}
}
