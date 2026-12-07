package com.ssafy.etf.member;

import static org.assertj.core.api.Assertions.*;

import java.time.Instant;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.transaction.annotation.Transactional;

import com.ssafy.etf.support.DbTest;

/**
 * DB 제약으로 계정과 닉네임이 겹치지 않는지 (MVP-A01). 동시에 가입해도 DB가 막는다.
 */
@DbTest
@Transactional
class MemberMapperTest {

	private static final Instant NOW = Instant.parse("2026-12-07T00:00:00Z");

	@Autowired
	private MemberMapper memberMapper;

	@Test
	@DisplayName("같은 이메일의 이메일 계정은 하나만 만들어진다")
	void allowsOnlyOneLocalAccountPerEmail() {
		long first = insertMember("회원하나");
		long second = insertMember("회원둘");
		memberMapper.insertLocalAccount(first, "user@example.com", "hash", NOW);

		assertThatThrownBy(() -> memberMapper.insertLocalAccount(second, "user@example.com", "hash", NOW))
			.isInstanceOf(DuplicateKeyException.class);
		assertThat(memberMapper.existsLocalAccountByEmail("user@example.com")).isTrue();
	}

	@Test
	@DisplayName("같은 회원번호의 카카오 계정은 하나만 만들어진다")
	void allowsOnlyOneKakaoAccountPerKakaoUserId() {
		long first = insertMember("회원하나");
		long second = insertMember("회원둘");
		memberMapper.insertSocialAccount(first, SocialProvider.KAKAO, "1234567890", NOW);

		assertThatThrownBy(() -> memberMapper.insertSocialAccount(second, SocialProvider.KAKAO, "1234567890", NOW))
			.isInstanceOf(DuplicateKeyException.class);
		assertThat(memberMapper.findMemberIdBySocialAccount(SocialProvider.KAKAO, "1234567890")).contains(first);
	}

	@Test
	@DisplayName("Etf가 있으면 etf는 쓸 수 없다")
	void treatsNicknameCaseInsensitively() {
		insertMember("Etf");

		assertThat(memberMapper.existsNickname("etf")).isTrue();
		assertThatThrownBy(() -> insertMember("etf")).isInstanceOf(DuplicateKeyException.class);
	}

	@Test
	@DisplayName("이메일 계정 회원의 닉네임, 로그인 방식, 이메일을 읽는다")
	void readsProfileOfEmailAccount() {
		long memberId = insertMember("이메일회원");
		memberMapper.insertLocalAccount(memberId, "user@example.com", "hash", NOW);

		assertThat(memberMapper.findProfile(memberId))
			.isEqualTo(new MemberProfile("이메일회원", LoginType.EMAIL, "user@example.com"));
	}

	@Test
	@DisplayName("카카오 계정 회원은 이메일 없이 읽는다")
	void readsProfileOfKakaoAccount() {
		long memberId = insertMember("카카오회원");
		memberMapper.insertSocialAccount(memberId, SocialProvider.KAKAO, "42", NOW);

		assertThat(memberMapper.findProfile(memberId))
			.isEqualTo(new MemberProfile("카카오회원", LoginType.KAKAO, null));
	}

	private long insertMember(String nickname) {
		NewMemberRow row = new NewMemberRow(nickname, MemberRole.USER, "2026-12-01", NOW, NOW);
		memberMapper.insertMember(row);
		return row.getId();
	}
}
