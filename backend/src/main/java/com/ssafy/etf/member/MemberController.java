package com.ssafy.etf.member;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import com.ssafy.etf.auth.AuthenticatedMember;
import com.ssafy.etf.global.config.OpenApiConfig;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;

@Tag(name = "member")
@RestController
public class MemberController {

	private final MemberService memberService;

	public MemberController(MemberService memberService) {
		this.memberService = memberService;
	}

	@Operation(summary = "내 정보", description = "닉네임, 로그인 방식, 이메일 계정이면 이메일")
	@SecurityRequirement(name = OpenApiConfig.BEARER_AUTH)
	@ApiResponse(responseCode = "200", description = "조회 성공")
	@ApiResponse(responseCode = "401", description = "UNAUTHORIZED, AUTH_TOKEN_EXPIRED, AUTH_TOKEN_INVALID")
	@ApiResponse(responseCode = "404", description = "MEMBER_NOT_FOUND")
	@GetMapping("/api/v1/members/me")
	public MyInfoResponse getMyInfo(
		@Parameter(hidden = true)
		@AuthenticationPrincipal
		AuthenticatedMember member) {
		return MyInfoResponse.from(memberService.getMyInfo(member.memberId()));
	}

	@Operation(summary = "닉네임 변경", description = "규칙은 가입과 같다. 내 닉네임은 중복으로 보지 않아 영문 대소문자만 바꿀 수 있다")
	@SecurityRequirement(name = OpenApiConfig.BEARER_AUTH)
	@ApiResponse(responseCode = "200", description = "변경 성공. 바뀐 내 정보")
	@ApiResponse(responseCode = "400", description = "INVALID_INPUT(닉네임 없음, 규칙 위반)")
	@ApiResponse(responseCode = "401", description = "UNAUTHORIZED, AUTH_TOKEN_EXPIRED, AUTH_TOKEN_INVALID")
	@ApiResponse(responseCode = "404", description = "MEMBER_NOT_FOUND")
	@ApiResponse(responseCode = "409", description = "MEMBER_NICKNAME_DUPLICATED")
	@PatchMapping("/api/v1/members/me")
	public MyInfoResponse changeNickname(
		@Parameter(hidden = true)
		@AuthenticationPrincipal
		AuthenticatedMember member,
		@Valid
		@RequestBody
		NicknameChangeRequest request) {
		return MyInfoResponse.from(memberService.changeNickname(member.memberId(), request.nickname()));
	}
}
