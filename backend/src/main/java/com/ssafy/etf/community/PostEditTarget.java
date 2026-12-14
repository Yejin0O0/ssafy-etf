package com.ssafy.etf.community;

/**
 * 글 수정 전에 잠가 읽는 글 행 (community 도메인 내부 전용). 작성자가 탈퇴했으면 {@code memberId}가 null이다.
 */
public class PostEditTarget {

	private long id;
	private Long memberId;
	private String etfTicker;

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

	public String getEtfTicker() {
		return etfTicker;
	}

	public void setEtfTicker(String etfTicker) {
		this.etfTicker = etfTicker;
	}
}
