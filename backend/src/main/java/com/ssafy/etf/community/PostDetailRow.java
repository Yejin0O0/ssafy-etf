package com.ssafy.etf.community;

import java.time.LocalDateTime;

/**
 * 게시글 상세 Mapper SQL 조회 결과 행 (community 도메인 내부 전용).
 */
public class PostDetailRow {

	private long id;
	private Long memberId;
	private String title;
	private String content;
	private String authorNickname;
	private String characterType;
	private LocalDateTime createdAt;
	private LocalDateTime updatedAt;
	private int commentCount;
	private String etfTicker;
	private Boolean etfIsDelisted;

	public long getId() {
		return id;
	}

	public void setId(long id) {
		this.id = id;
	}

	public Long getMemberId() {
		return memberId;
	}

	public void setMemberId(Long memberId) {
		this.memberId = memberId;
	}

	public String getTitle() {
		return title;
	}

	public void setTitle(String title) {
		this.title = title;
	}

	public String getContent() {
		return content;
	}

	public void setContent(String content) {
		this.content = content;
	}

	public String getAuthorNickname() {
		return authorNickname;
	}

	public void setAuthorNickname(String authorNickname) {
		this.authorNickname = authorNickname;
	}

	public String getCharacterType() {
		return characterType;
	}

	public void setCharacterType(String characterType) {
		this.characterType = characterType;
	}

	public LocalDateTime getCreatedAt() {
		return createdAt;
	}

	public void setCreatedAt(LocalDateTime createdAt) {
		this.createdAt = createdAt;
	}

	public LocalDateTime getUpdatedAt() {
		return updatedAt;
	}

	public void setUpdatedAt(LocalDateTime updatedAt) {
		this.updatedAt = updatedAt;
	}

	public int getCommentCount() {
		return commentCount;
	}

	public void setCommentCount(int commentCount) {
		this.commentCount = commentCount;
	}

	public String getEtfTicker() {
		return etfTicker;
	}

	public void setEtfTicker(String etfTicker) {
		this.etfTicker = etfTicker;
	}

	public Boolean getEtfIsDelisted() {
		return etfIsDelisted;
	}

	public void setEtfIsDelisted(Boolean etfIsDelisted) {
		this.etfIsDelisted = etfIsDelisted;
	}
}
