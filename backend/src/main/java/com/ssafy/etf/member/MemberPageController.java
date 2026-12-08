package com.ssafy.etf.member;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.ssafy.etf.auth.AuthenticatedMember;
import com.ssafy.etf.community.PostListResponse;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;

@Tag(name = "member")
@RestController
public class MemberPageController {

	private final MemberPageService memberPageService;

	public MemberPageController(MemberPageService memberPageService) {
		this.memberPageService = memberPageService;
	}

	@Operation(summary = "공개 회원 페이지 조회", description = "이메일과 로그인 방식 등 비공개 정보는 포함하지 않는다. 인증 선택: 토큰이 없으면 비회원으로 보고, "
		+ "보낸 토큰이 만료·무효면 401을 준다")
	@ApiResponse(responseCode = "200", description = "조회 성공")
	@ApiResponse(responseCode = "400", description = "MALFORMED_REQUEST")
	@ApiResponse(responseCode = "401", description = "AUTH_TOKEN_EXPIRED, AUTH_TOKEN_INVALID")
	@ApiResponse(responseCode = "404", description = "MEMBER_NOT_FOUND")
	@GetMapping("/api/v1/members/{memberId}")
	public MemberPageResponse getMemberPage(
		@PathVariable
		long memberId,
		@Parameter(hidden = true)
		@AuthenticationPrincipal
		AuthenticatedMember viewer) {
		return memberPageService.getMember(memberId, viewer == null ? null : viewer.memberId());
	}

	@Operation(summary = "회원이 작성한 게시글 목록", description = "삭제되지 않은 글. 작성 시각 내림차순, 같으면 글 ID 내림차순")
	@ApiResponse(responseCode = "200", description = "조회 성공")
	@ApiResponse(responseCode = "400", description = "INVALID_INPUT, MALFORMED_REQUEST")
	@ApiResponse(responseCode = "404", description = "MEMBER_NOT_FOUND")
	@GetMapping("/api/v1/members/{memberId}/posts")
	public PostListResponse getMemberPosts(
		@PathVariable
		long memberId,
		@Min(0)
		@RequestParam(defaultValue = "0")
		int page,
		@Min(1)
		@Max(100)
		@RequestParam(defaultValue = "10")
		int size) {
		return memberPageService.getMemberPosts(memberId, page, size);
	}

	@Operation(summary = "팔로워 목록", description = "이 회원을 팔로우하는 회원. 팔로우 시각 내림차순, 같으면 회원 ID 내림차순 (MVP-C19)")
	@ApiResponse(responseCode = "200", description = "조회 성공")
	@ApiResponse(responseCode = "400", description = "INVALID_INPUT, MALFORMED_REQUEST")
	@ApiResponse(responseCode = "404", description = "MEMBER_NOT_FOUND")
	@GetMapping("/api/v1/members/{memberId}/followers")
	public FollowMemberListResponse getFollowers(
		@PathVariable
		long memberId,
		@Min(0)
		@RequestParam(defaultValue = "0")
		int page,
		@Min(1)
		@Max(100)
		@RequestParam(defaultValue = "20")
		int size) {
		return memberPageService.getFollowers(memberId, page, size);
	}

	@Operation(summary = "팔로잉 목록", description = "이 회원이 팔로우하는 회원. 팔로우 시각 내림차순, 같으면 회원 ID 내림차순 (MVP-C19)")
	@ApiResponse(responseCode = "200", description = "조회 성공")
	@ApiResponse(responseCode = "400", description = "INVALID_INPUT, MALFORMED_REQUEST")
	@ApiResponse(responseCode = "404", description = "MEMBER_NOT_FOUND")
	@GetMapping("/api/v1/members/{memberId}/following")
	public FollowMemberListResponse getFollowings(
		@PathVariable
		long memberId,
		@Min(0)
		@RequestParam(defaultValue = "0")
		int page,
		@Min(1)
		@Max(100)
		@RequestParam(defaultValue = "20")
		int size) {
		return memberPageService.getFollowings(memberId, page, size);
	}
}
