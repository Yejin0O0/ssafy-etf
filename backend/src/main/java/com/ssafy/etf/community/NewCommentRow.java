package com.ssafy.etf.community;

import java.time.LocalDateTime;

/**
 * {@code comment} 행을 넣을 때 쓴다. 넣은 뒤 MyBatis가 만들어진 {@code id}를 채운다.
 *
 * @see CommentMapper#insertComment(NewCommentRow)
 */
public class NewCommentRow {

	private Long id;
	private final long postId;
	private final long memberId;
	private final String content;
	private final LocalDateTime createdAt;

	/**
	 * @param createdAt UTC 시각
	 */
	public NewCommentRow(long postId, long memberId, String content, LocalDateTime createdAt) {
		this.postId = postId;
		this.memberId = memberId;
		this.content = content;
		this.createdAt = createdAt;
	}

	public Long getId() {
		return id;
	}

	public void setId(Long id) {
		this.id = id;
	}

	public long getPostId() {
		return postId;
	}

	public long getMemberId() {
		return memberId;
	}

	public String getContent() {
		return content;
	}

	public LocalDateTime getCreatedAt() {
		return createdAt;
	}
}
