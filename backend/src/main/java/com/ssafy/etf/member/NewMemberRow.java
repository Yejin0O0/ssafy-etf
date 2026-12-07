package com.ssafy.etf.member;

import java.time.Instant;

/**
 * {@code member} 행을 넣을 때 쓴다. 넣은 뒤 MyBatis가 만들어진 {@code id}를 채운다.
 */
public class NewMemberRow {

	private Long id;
	private final String nickname;
	private final MemberRole role;
	private final String termsVersion;
	private final Instant termsAgreedAt;

	public NewMemberRow(String nickname, MemberRole role, String termsVersion, Instant termsAgreedAt) {
		this.nickname = nickname;
		this.role = role;
		this.termsVersion = termsVersion;
		this.termsAgreedAt = termsAgreedAt;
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
}
