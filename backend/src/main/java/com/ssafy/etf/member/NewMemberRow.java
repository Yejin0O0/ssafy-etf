package com.ssafy.etf.member;

import java.time.Instant;

/**
 * {@code member} 행 추가용. 저장 뒤 MyBatis가 {@link #id}를 채운다.
 */
public class NewMemberRow {

	private Long id;
	private final String nickname;
	private final MemberRole role;
	private final String termsVersion;
	private final Instant termsAgreedAt;
	private final Instant createdAt;

	public NewMemberRow(String nickname, MemberRole role, String termsVersion, Instant termsAgreedAt,
		Instant createdAt) {
		this.nickname = nickname;
		this.role = role;
		this.termsVersion = termsVersion;
		this.termsAgreedAt = termsAgreedAt;
		this.createdAt = createdAt;
	}

	public Long getId() {
		return id;
	}

	public void setId(Long id) {
		this.id = id;
	}

	public String getNickname() {
		return nickname;
	}

	public MemberRole getRole() {
		return role;
	}

	public String getTermsVersion() {
		return termsVersion;
	}

	public Instant getTermsAgreedAt() {
		return termsAgreedAt;
	}

	public Instant getCreatedAt() {
		return createdAt;
	}
}
