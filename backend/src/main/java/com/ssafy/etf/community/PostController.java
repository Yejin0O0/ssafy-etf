package com.ssafy.etf.community;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.ssafy.etf.auth.AuthenticatedMember;
import com.ssafy.etf.global.config.OpenApiConfig;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;

@Tag(name = "community")
@RestController
@RequestMapping("/api/v1")
public class PostController {

	private final PostService postService;

	public PostController(PostService postService) {
		this.postService = postService;
	}

	@Operation(summary = "게시글 목록 조회")
	@GetMapping("/posts")
	public PostListResponse getPosts(
		@Min(0)
		@RequestParam(defaultValue = "0")
		int page,
		@Min(1)
		@Max(100)
		@RequestParam(defaultValue = "20")
		int size) {
		return postService.getPostList(page, size);
	}

	@Operation(summary = "커뮤니티 팔로잉 탭 글 목록 조회", description = "지금 팔로우 중인 회원의 삭제되지 않은 글. 정렬·행은 게시글 목록과 같다(MVP-C20)")
	@ApiResponse(responseCode = "200", description = "조회 성공")
	@ApiResponse(responseCode = "401", description = "UNAUTHORIZED")
	@SecurityRequirement(name = OpenApiConfig.BEARER_AUTH)
	@GetMapping("/posts/following")
	public FollowingPostListResponse getFollowingPosts(
		@Min(0)
		@RequestParam(defaultValue = "0")
		int page,
		@Min(1)
		@Max(100)
		@RequestParam(defaultValue = "20")
		int size,
		@Parameter(hidden = true)
		@AuthenticationPrincipal
		AuthenticatedMember member) {
		return postService.getFollowingPosts(member.memberId(), page, size);
	}

	@Operation(summary = "게시글 상세 조회")
	@ApiResponse(responseCode = "200", description = "조회 성공")
	@ApiResponse(responseCode = "401", description = "AUTH_TOKEN_EXPIRED, AUTH_TOKEN_INVALID")
	@ApiResponse(responseCode = "404", description = "POST_NOT_FOUND")
	@GetMapping("/posts/{postId}")
	public PostDetailItem getPostDetail(
		@PathVariable
		long postId,
		@Parameter(hidden = true)
		@AuthenticationPrincipal
		AuthenticatedMember member) {
		Long memberId = member != null ? member.memberId() : null;
		return postService.getPostDetail(postId, memberId);
	}

	@Operation(summary = "게시글 작성", description = "제목·본문은 줄바꿈을 LF로 바꾸고 앞뒤 공백을 뺀 값으로 검사·저장한다(MVP-C03)")
	@ApiResponse(responseCode = "201", description = "작성 성공. 만든 글을 돌려준다")
	@ApiResponse(responseCode = "400", description = "INVALID_INPUT (REQUIRED·TOO_LONG, ETF_NOT_SELECTABLE)")
	@ApiResponse(responseCode = "401", description = "UNAUTHORIZED, AUTH_TOKEN_EXPIRED, AUTH_TOKEN_INVALID")
	@ApiResponse(responseCode = "404", description = "MEMBER_NOT_FOUND (작성자가 그사이 탈퇴함)")
	@SecurityRequirement(name = OpenApiConfig.BEARER_AUTH)
	@PostMapping("/posts")
	@ResponseStatus(HttpStatus.CREATED)
	public PostDetailItem createPost(
		@Valid
		@RequestBody
		PostCreateRequest request,
		@Parameter(hidden = true)
		@AuthenticationPrincipal
		AuthenticatedMember member) {
		return postService.createPost(member.memberId(), request);
	}

	@Operation(summary = "게시글 수정", description = "작성자 본인만 제목·본문·ETF 태그를 바꾼다. 입력은 작성과 같고, 기존 태그는 상장폐지돼도 둘 수 있다(MVP-C04)")
	@ApiResponse(responseCode = "200", description = "수정 성공. 수정된 글을 돌려준다")
	@ApiResponse(responseCode = "400", description = "INVALID_INPUT (REQUIRED·TOO_LONG, ETF_NOT_SELECTABLE)")
	@ApiResponse(responseCode = "401", description = "UNAUTHORIZED, AUTH_TOKEN_EXPIRED, AUTH_TOKEN_INVALID")
	@ApiResponse(responseCode = "403", description = "FORBIDDEN (남의 글, 탈퇴한 회원의 글)")
	@ApiResponse(responseCode = "404", description = "POST_NOT_FOUND")
	@SecurityRequirement(name = OpenApiConfig.BEARER_AUTH)
	@PatchMapping("/posts/{postId}")
	public PostDetailItem updatePost(
		@PathVariable
		long postId,
		@Valid
		@RequestBody
		PostUpdateRequest request,
		@Parameter(hidden = true)
		@AuthenticationPrincipal
		AuthenticatedMember member) {
		return postService.updatePost(postId, member.memberId(), request);
	}

	@Operation(summary = "게시글 삭제", description = "작성자 본인만 소프트 삭제한다. 역할과 관계없고, 작성자가 탈퇴한 글은 누구도 지울 수 없다(MVP-C05)")
	@ApiResponse(responseCode = "204", description = "삭제 성공")
	@ApiResponse(responseCode = "401", description = "UNAUTHORIZED, AUTH_TOKEN_EXPIRED, AUTH_TOKEN_INVALID")
	@ApiResponse(responseCode = "403", description = "FORBIDDEN(작성자가 아니거나 작성자가 탈퇴함)")
	@ApiResponse(responseCode = "404", description = "POST_NOT_FOUND(없거나 이미 삭제됨)")
	@SecurityRequirement(name = OpenApiConfig.BEARER_AUTH)
	@DeleteMapping("/posts/{postId}")
	public ResponseEntity<Void> deletePost(
		@PathVariable
		long postId,
		@Parameter(hidden = true)
		@AuthenticationPrincipal
		AuthenticatedMember member) {
		postService.deletePost(postId, member.memberId());
		return ResponseEntity.noContent().build();
	}
}
