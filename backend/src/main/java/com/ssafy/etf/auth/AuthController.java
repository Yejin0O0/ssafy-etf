package com.ssafy.etf.auth;

import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.CookieValue;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.cors.CorsUtils;

import com.ssafy.etf.member.MemberService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;

/**
 * 이메일 로그인, 로그인 토큰 재발급, 로그아웃, 닉네임 확인 (MVP-A01·A02). 모두 로그인 없이 부를 수 있다.
 */
@Tag(name = "auth")
@RestController
public class AuthController {

	private final LoginTokenService loginTokenService;
	private final LoginService loginService;
	private final MemberService memberService;

	public AuthController(LoginTokenService loginTokenService, LoginService loginService,
		MemberService memberService) {
		this.loginTokenService = loginTokenService;
		this.loginService = loginService;
		this.memberService = memberService;
	}

	@Operation(summary = "이메일 로그인", description = "Access(본문)와 Refresh(쿠키)를 준다. "
		+ "같은 이메일로 5번 연속 틀리면 10분 동안 잠긴다(가입하지 않은 이메일도 같다).")
	@ApiResponse(responseCode = "200", description = "로그인 성공. Set-Cookie로 Refresh를 준다")
	@ApiResponse(responseCode = "400", description = "INVALID_INPUT(이메일·비밀번호 없음)")
	@ApiResponse(responseCode = "401", description = "AUTH_LOGIN_FAILED(이메일 또는 비밀번호 불일치)")
	@ApiResponse(responseCode = "429", description = "AUTH_LOGIN_LOCKED(5번 연속 실패, 10분 잠금)")
	@PostMapping("/api/v1/auth/login")
	public ResponseEntity<AccessTokenResponse> login(
		@Valid
		@RequestBody
		LoginRequest request) {
		LoginTokens tokens = loginService.login(request.email(), request.password());
		return withRefreshCookie(tokens);
	}

	@Operation(summary = "로그인 토큰 재발급", description = "Refresh 쿠키로 새 Access(본문)와 새 Refresh(쿠키)를 준다. "
		+ "쓴 Refresh는 다시 쓸 수 없다(Rotation).")
	@ApiResponse(responseCode = "200", description = "재발급 성공. Set-Cookie로 새 Refresh를 준다")
	@ApiResponse(responseCode = "401", description = "AUTH_REFRESH_INVALID, AUTH_REFRESH_RETRY, AUTH_REFRESH_REUSED")
	@PostMapping("/api/v1/auth/refresh")
	public ResponseEntity<AccessTokenResponse> refresh(
		@Parameter(hidden = true)
		@CookieValue(name = RefreshTokenCookie.NAME, required = false)
		String refreshToken) {
		return withRefreshCookie(loginTokenService.refresh(refreshToken));
	}

	@Operation(summary = "로그아웃", description = "Refresh 쿠키의 로그인 묶음과, 유효한 Access를 보냈으면 그 묶음을 끝내고 "
		+ "Refresh 쿠키를 만료시킨다. 끝난 묶음의 Access·Refresh는 다음 요청부터 거부된다. "
		+ "로그인하지 않았거나 이미 로그아웃했어도 성공한다. 교차 사이트 요청이나 다른 Origin의 요청은 "
		+ "쿠키와 로그인 묶음을 바꾸지 않고 204만 반환한다. 카카오 계정의 카카오 쪽 로그아웃은 하지 않는다.")
	@ApiResponse(responseCode = "204", description = "동일 출처 로그아웃 완료 시 Refresh 쿠키를 만료시킨다. 외부 출처 요청은 변경 없이 무시한다")
	@PostMapping("/api/v1/auth/logout")
	public ResponseEntity<Void> logout(
		@Parameter(hidden = true)
		HttpServletRequest request,
		@Parameter(hidden = true)
		@CookieValue(name = RefreshTokenCookie.NAME, required = false)
		String refreshToken,
		@Parameter(hidden = true)
		@AuthenticationPrincipal
		AuthenticatedMember member) {
		// Strict 쿠키가 요청에 없더라도 외부 사이트의 최상위 POST 응답은 기존 쿠키를 만료시킬 수 있다.
		String fetchSite = request.getHeader("Sec-Fetch-Site");
		if ("cross-site".equals(fetchSite)
			|| (!"same-origin".equals(fetchSite) && CorsUtils.isCorsRequest(request))) {
			return ResponseEntity.noContent().build();
		}
		loginTokenService.logout(refreshToken, member == null ? null : member.familyId());
		return ResponseEntity.noContent()
			.header(HttpHeaders.SET_COOKIE, RefreshTokenCookie.expired().toString())
			.build();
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

	private static ResponseEntity<AccessTokenResponse> withRefreshCookie(LoginTokens tokens) {
		return ResponseEntity.ok()
			.header(HttpHeaders.SET_COOKIE, RefreshTokenCookie.of(tokens.refreshToken()).toString())
			.body(new AccessTokenResponse(tokens.accessToken()));
	}
}
