package com.ssafy.etf.community;

/**
 * 수정·삭제할 댓글의 작성자 확인용 행. 작성자가 탈퇴했으면 {@code memberId}가 null이다(ON DELETE SET NULL).
 */
public class CommentAuthorRow {

	private long id;
	private Long memberId;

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
}
