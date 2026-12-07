package com.ssafy.etf.community;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import io.swagger.v3.oas.annotations.Operation;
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
}
