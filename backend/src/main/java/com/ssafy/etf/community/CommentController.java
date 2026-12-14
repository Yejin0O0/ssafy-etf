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

@Tag(name = "community")
@RestController
@RequestMapping("/api/v1")
public class CommentController {

	private final CommentService commentService;

	public CommentController(CommentService commentService) {
		this.commentService = commentService;
	}

	@Operation(summary = "댓글 목록 조회", description = "삭제되지 않은 댓글 전체를 작성 시각·ID 오름차순으로. 페이지는 없다(MVP-C06)")
	@ApiResponse(responseCode = "200", description = "조회 성공")
	@ApiResponse(responseCode = "401", description = "AUTH_TOKEN_EXPIRED, AUTH_TOKEN_INVALID")
	@ApiResponse(responseCode = "404", description = "POST_NOT_FOUND")
	@GetMapping("/posts/{postId}/comments")
	public CommentListResponse getComments(
		@PathVariable
		long postId,
		@Parameter(hidden = true)
		@AuthenticationPrincipal
		AuthenticatedMember member) {
		Long memberId = member != null ? member.memberId() : null;
		return commentService.getComments(postId, memberId);
	}

	@Operation(summary = "댓글 작성", description = "본문은 줄바꿈을 LF로 바꾸고 앞뒤 공백을 뺀 값으로 검사·저장한다(MVP-C07)")
	@ApiResponse(responseCode = "201", description = "작성 성공. 만든 댓글을 돌려준다")
	@ApiResponse(responseCode = "400", description = "INVALID_INPUT (REQUIRED·TOO_LONG)")
	@ApiResponse(responseCode = "401", description = "UNAUTHORIZED, AUTH_TOKEN_EXPIRED, AUTH_TOKEN_INVALID")
	@ApiResponse(responseCode = "404", description = "POST_NOT_FOUND, MEMBER_NOT_FOUND (작성자가 그사이 탈퇴함)")
	@SecurityRequirement(name = OpenApiConfig.BEARER_AUTH)
	@PostMapping("/posts/{postId}/comments")
	@ResponseStatus(HttpStatus.CREATED)
	public CommentItem createComment(
		@PathVariable
		long postId,
		@Valid
		@RequestBody
		CommentCreateRequest request,
		@Parameter(hidden = true)
		@AuthenticationPrincipal
		AuthenticatedMember member) {
		return commentService.createComment(postId, member.memberId(), request);
	}

	@Operation(summary = "댓글 삭제", description = "작성자 본인만 소프트 삭제한다. 역할과 관계없고, 작성자가 탈퇴한 댓글은 누구도 지울 수 없다(MVP-C09)")
	@ApiResponse(responseCode = "204", description = "삭제 성공")
	@ApiResponse(responseCode = "401", description = "UNAUTHORIZED, AUTH_TOKEN_EXPIRED, AUTH_TOKEN_INVALID")
	@ApiResponse(responseCode = "403", description = "FORBIDDEN(작성자가 아니거나 작성자가 탈퇴함)")
	@ApiResponse(responseCode = "404", description = "POST_NOT_FOUND(글 없음·삭제됨), COMMENT_NOT_FOUND(댓글 없음·이미 삭제됨)")
	@SecurityRequirement(name = OpenApiConfig.BEARER_AUTH)
	@DeleteMapping("/posts/{postId}/comments/{commentId}")
	public ResponseEntity<Void> deleteComment(
		@PathVariable
		long postId,
		@PathVariable
		long commentId,
		@Parameter(hidden = true)
		@AuthenticationPrincipal
		AuthenticatedMember member) {
		commentService.deleteComment(postId, commentId, member.memberId());
		return ResponseEntity.noContent().build();
	}

	@Operation(summary = "댓글 수정", description = "작성자 본인만 고친다. 탈퇴한 회원의 댓글은 누구도 고칠 수 없다. 본문 규칙은 작성과 같다(MVP-C08)")
	@ApiResponse(responseCode = "200", description = "수정 성공. 고친 댓글을 돌려준다(updatedAt이 있으면 '(수정됨)')")
	@ApiResponse(responseCode = "400", description = "INVALID_INPUT (REQUIRED·TOO_LONG)")
	@ApiResponse(responseCode = "401", description = "UNAUTHORIZED, AUTH_TOKEN_EXPIRED, AUTH_TOKEN_INVALID")
	@ApiResponse(responseCode = "403", description = "FORBIDDEN(작성자가 아니거나 작성자가 탈퇴함)")
	@ApiResponse(responseCode = "404", description = "POST_NOT_FOUND(글이 없거나 삭제됨), COMMENT_NOT_FOUND(그 글에 댓글이 없거나 삭제됨)")
	@SecurityRequirement(name = OpenApiConfig.BEARER_AUTH)
	@PatchMapping("/posts/{postId}/comments/{commentId}")
	public CommentItem updateComment(
		@PathVariable
		long postId,
		@PathVariable
		long commentId,
		@Valid
		@RequestBody
		CommentUpdateRequest request,
		@Parameter(hidden = true)
		@AuthenticationPrincipal
		AuthenticatedMember member) {
		return commentService.updateComment(postId, commentId, member.memberId(), request);
	}
}
