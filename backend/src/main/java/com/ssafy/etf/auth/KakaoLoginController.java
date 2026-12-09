package com.ssafy.etf.auth;

import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.ssafy.etf.global.exception.BusinessException;
import com.ssafy.etf.member.MemberService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;

/**
 * 카카오 로그인 마무리 (MVP-A02). 콜백에서 받은 로그인용 쿠키를 토큰으로 바꾼다.
 */
@Tag(name = "auth")
@RestController
public class KakaoLoginController {

	private final MemberService memberService;
	private final LoginTokenService loginTokenService;
	private final KakaoLoginCookie loginCookie;

	KakaoLoginController(MemberService memberService, LoginTokenService loginTokenService,
		KakaoLoginCookie loginCookie) {
		this.memberService = memberService;
		this.loginTokenService = loginTokenService;
		this.loginCookie = loginCookie;
	}

	@Operation(summary = "카카오 로그인 마무리", description = "로그인용 쿠키의 카카오 회원에게 Access(본문)와 Refresh(쿠키)를 주고 "
		+ "시도 번호가 쿠키와 같을 때 로그인용 쿠키를 지운다. FE의 /auth/callback에서 부른다.")
	@ApiResponse(responseCode = "200", description = "로그인 성공. Set-Cookie로 Refresh를 준다")
	@ApiResponse(responseCode = "401", description = "AUTH_OAUTH_FAILED(쿠키 없음, 만료, 시도 불일치, 회원 없음)")
	@PostMapping("/api/v1/auth/kakao/login")
	public ResponseEntity<AccessTokenResponse> login(
		@Parameter(hidden = true)
		HttpServletRequest request,
		@RequestParam(required = false)
		String attemptId) {
		if (!KakaoLoginCookie.validAttemptId(attemptId)) {
			throw new BusinessException(AuthErrorCode.AUTH_OAUTH_FAILED, "카카오 로그인부터 다시 해 주세요.");
		}
		String cookie = null;
		if (request.getCookies() != null) {
			for (Cookie candidate : request.getCookies()) {
				if (KakaoLoginCookie.name(attemptId).equals(candidate.getName())) {
					cookie = candidate.getValue();
					break;
				}
			}
		}
		var member = loginCookie.kakaoUserId(cookie, attemptId)
			.flatMap(memberService::findKakaoMember)
			.orElseThrow(() -> new BusinessException(AuthErrorCode.AUTH_OAUTH_FAILED, "카카오 로그인부터 다시 해 주세요."));
		LoginTokens tokens = loginTokenService.issue(member.memberId(), member.role());
		return ResponseEntity.ok()
			.header(HttpHeaders.SET_COOKIE, RefreshTokenCookie.of(tokens.refreshToken()).toString())
			.header(HttpHeaders.SET_COOKIE, loginCookie.expired(attemptId).toString())
			.body(new AccessTokenResponse(tokens.accessToken()));
	}
}
