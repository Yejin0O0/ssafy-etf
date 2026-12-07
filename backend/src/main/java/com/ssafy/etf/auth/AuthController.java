package com.ssafy.etf.auth;

import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.CookieValue;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.ssafy.etf.member.MemberService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;

/**
 * 로그인 토큰 재발급과 닉네임 확인 (MVP-A01·A02). 둘 다 로그인 없이 부른다.
 */
@Tag(name = "auth")
@RestController
public class AuthController {

	private final LoginTokenService loginTokenService;
	private final MemberService memberService;

	public AuthController(LoginTokenService loginTokenService, MemberService memberService) {
		this.loginTokenService = loginTokenService;
		this.memberService = memberService;
	}

	@Operation(summary = "로그인 토큰 재발급", description = "Refresh 쿠키로 새 Access(본문)와 새 Refresh(쿠키)를 준다. "
		+ "쓴 Refresh는 다시 쓸 수 없다(Rotation).")
	@ApiResponse(responseCode = "200", description = "재발급 성공. Set-Cookie로 새 Refresh를 준다")
	@ApiResponse(responseCode = "401", description = "AUTH_REFRESH_INVALID, AUTH_REFRESH_RETRY(한 번 더 시도), AUTH_REFRESH_REUSED")
	@PostMapping("/api/v1/auth/refresh")
	public ResponseEntity<AccessTokenResponse> refresh(
		@Parameter(hidden = true)
		@CookieValue(name = RefreshTokenCookie.NAME, required = false)
		String refreshToken) {
		LoginTokens tokens = loginTokenService.refresh(refreshToken);
		return ResponseEntity.ok()
			.header(HttpHeaders.SET_COOKIE, RefreshTokenCookie.of(tokens.refreshToken()).toString())
			.body(new AccessTokenResponse(tokens.accessToken()));
	}

	@Operation(summary = "닉네임 사용 가능 여부", description = "2~10자 한글(완성형)·영문·숫자, 영문 대소문자 무시 중복 불가")
	@ApiResponse(responseCode = "200", description = "확인 결과. 쓸 수 없으면 reason에 이유")
	@ApiResponse(responseCode = "400", description = "INVALID_INPUT(nickname 없음)")
	@GetMapping("/api/v1/auth/nicknames/availability")
	public NicknameAvailabilityResponse checkNickname(
		@RequestParam
		String nickname) {
		return NicknameAvailabilityResponse.from(memberService.checkNickname(nickname));
	}
}
