package com.ssafy.etf.member;

import static com.ssafy.etf.global.exception.ProblemResponse.*;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RestController;

import com.ssafy.etf.auth.AuthenticatedMember;
import com.ssafy.etf.global.config.OpenApiConfig;
import com.ssafy.etf.global.exception.ProblemResponse;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;

/**
 * 팔로우·언팔로우 (MVP-C18). 회원 전용이고 같은 요청을 반복해도 결과가 같다.
 * 오류 응답은 {@link ProblemResponse} 스키마로 명세한다(정상 반환형이 오류 응답에 붙지 않게).
 */
@Tag(name = "member")
@RestController
public class FollowController {

	private final FollowService followService;

	public FollowController(FollowService followService) {
		this.followService = followService;
	}

	@Operation(summary = "팔로우", description = "이미 팔로우 중이어도 성공한다. 팔로우 수 제한은 없다.")
	@SecurityRequirement(name = OpenApiConfig.BEARER_AUTH)
	// @formatter:off (오류 응답 명세가 한 줄 120자를 넘는다)
	@ApiResponse(responseCode = "200", description = "팔로우 성공 (이미 팔로우 중이어도 성공)")
	@ApiResponse(responseCode = "400", description = "FOLLOW_SELF_NOT_ALLOWED, MALFORMED_REQUEST",
		content = @Content(mediaType = MEDIA_TYPE, schema = @Schema(implementation = ProblemResponse.class)))
	@ApiResponse(responseCode = "401", description = "UNAUTHORIZED, AUTH_TOKEN_EXPIRED, AUTH_TOKEN_INVALID",
		content = @Content(mediaType = MEDIA_TYPE, schema = @Schema(implementation = ProblemResponse.class)))
	@ApiResponse(responseCode = "404", description = "MEMBER_NOT_FOUND (대상이 없거나 탈퇴함. 처리 중 탈퇴해 저장이 실패해도 같다)",
		content = @Content(mediaType = MEDIA_TYPE, schema = @Schema(implementation = ProblemResponse.class)))
	// @formatter:on
	@PutMapping("/api/v1/members/{memberId}/follow")
	public FollowResponse follow(
		@Parameter(description = "팔로우할 회원 ID")
		@PathVariable
		long memberId,
		@Parameter(hidden = true)
		@AuthenticationPrincipal
		AuthenticatedMember member) {
		return FollowResponse.from(followService.follow(member.memberId(), memberId));
	}

	@Operation(summary = "언팔로우", description = "팔로우하지 않았거나 대상이 탈퇴했어도 성공한다. "
		+ "화면이 버튼과 수를 맞추도록 API 규약 5절의 204 대신 본문 있는 200을 준다.")
	@SecurityRequirement(name = OpenApiConfig.BEARER_AUTH)
	// @formatter:off
	@ApiResponse(responseCode = "200", description = "언팔로우 성공 (팔로우하지 않았거나 대상이 탈퇴했어도 성공)")
	@ApiResponse(responseCode = "400", description = "FOLLOW_SELF_NOT_ALLOWED, MALFORMED_REQUEST",
		content = @Content(mediaType = MEDIA_TYPE, schema = @Schema(implementation = ProblemResponse.class)))
	@ApiResponse(responseCode = "401", description = "UNAUTHORIZED, AUTH_TOKEN_EXPIRED, AUTH_TOKEN_INVALID",
		content = @Content(mediaType = MEDIA_TYPE, schema = @Schema(implementation = ProblemResponse.class)))
	// @formatter:on
	@DeleteMapping("/api/v1/members/{memberId}/follow")
	public FollowResponse unfollow(
		@Parameter(description = "언팔로우할 회원 ID")
		@PathVariable
		long memberId,
		@Parameter(hidden = true)
		@AuthenticationPrincipal
		AuthenticatedMember member) {
		return FollowResponse.from(followService.unfollow(member.memberId(), memberId));
	}
}
