package com.ssafy.etf.community;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.ssafy.etf.auth.AuthenticatedMember;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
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

	@Operation(summary = "게시글 상세 조회")
	@ApiResponse(responseCode = "200", description = "조회 성공")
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
}
