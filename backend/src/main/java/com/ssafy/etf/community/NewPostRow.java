package com.ssafy.etf.community;

import java.time.LocalDateTime;

/**
 * {@code post} 행을 넣을 때 쓴다. 넣은 뒤 MyBatis가 만들어진 {@code id}를 채운다.
 *
 * @see PostMapper#insertPost(NewPostRow)
 */
public class NewPostRow {

	private Long id;
	private final long memberId;
	private final String title;
	private final String content;
	private final String etfTicker;
	private final LocalDateTime createdAt;

	/**
	 * @param etfTicker 태그가 없으면 null
	 * @param createdAt UTC 시각
	 */
	public NewPostRow(long memberId, String title, String content, String etfTicker, LocalDateTime createdAt) {
		this.memberId = memberId;
		this.title = title;
		this.content = content;
		this.etfTicker = etfTicker;
		this.createdAt = createdAt;
	}

	public Long getId() {
		return id;
	}

	public void setId(Long id) {
		this.id = id;
	}

	public long getMemberId() {
		return memberId;
	}

	public String getTitle() {
		return title;
	}

	public String getContent() {
		return content;
	}

	public String getEtfTicker() {
		return etfTicker;
	}

	public LocalDateTime getCreatedAt() {
		return createdAt;
	}
}
