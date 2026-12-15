package com.ssafy.etf.auth;

import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import com.ssafy.etf.global.config.OpenApiConfig;
import com.ssafy.etf.member.MemberWithdrawalService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;

@Tag(name = "member")
@RestController
public class WithdrawalController {
	private final MemberWithdrawalService service;

	public WithdrawalController(MemberWithdrawalService service) {
		this.service = service;
	}

	@Operation(summary = "회원 탈퇴", description = "계정과 연관 데이터를 삭제한다. 이메일 계정은 현재 비밀번호를 확인하고, "
		+ "틀린 횟수는 로그인 실패와 합쳐 센다(같은 이메일 5번 연속이면 10분 잠금, 맞히면 초기화). "
		+ "카카오 계정은 본문 없이 보낸다(확인 버튼). 카카오 계정은 삭제 뒤 카카오에 연결 끊기를 요청하며, 그 요청이 실패해도 204다. "
		+ "모든 로그인 토큰은 이후 인증 요청부터 거부된다. "
		+ "Refresh 쿠키는 만료시키지 않는다. 탈퇴한 회원의 쿠키로 재발급하면 AUTH_REFRESH_INVALID로 거부된다. "
		+ "다른 탭에서 로그인한 계정의 유효한 쿠키로는 새 토큰을 받을 수 있다.")
	@SecurityRequirement(name = OpenApiConfig.BEARER_AUTH)
	@ApiResponse(responseCode = "204", description = "삭제 완료")
	@ApiResponse(responseCode = "400", description = "MEMBER_WITHDRAWAL_PASSWORD_MISMATCH(비밀번호 불일치), "
		+ "INVALID_INPUT(이메일 계정의 비밀번호 누락·길이 초과), MALFORMED_REQUEST")
	@ApiResponse(responseCode = "401", description = "UNAUTHORIZED, AUTH_TOKEN_EXPIRED, AUTH_TOKEN_INVALID")
	@ApiResponse(responseCode = "404", description = "MEMBER_NOT_FOUND(이미 탈퇴함)")
	@ApiResponse(responseCode = "429", description = "MEMBER_WITHDRAWAL_LOCKED(로그인·탈퇴 확인을 합쳐 5번 연속 틀려 10분 잠김. "
		+ "맞는 비밀번호도 거절하고 데이터는 그대로다)")
	@DeleteMapping("/api/v1/members/me")
	public ResponseEntity<Void> withdraw(
		@Parameter(hidden = true)
		@AuthenticationPrincipal
		AuthenticatedMember member,
		@Valid
		@RequestBody(required = false)
		WithdrawalRequest request) {
		service.withdraw(member.memberId(), request == null ? null : request.password());
		// Refresh 쿠키(Path=/api/v1/auth)는 이 요청에 실리지 않아 누구의 쿠키인지 모른다.
		// 다른 탭의 다른 계정 쿠키를 지우지 않게 만료시키지 않는다 (#132)
		return ResponseEntity.noContent().build();
	}
}
