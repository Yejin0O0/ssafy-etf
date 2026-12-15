package com.ssafy.etf.member;

import static org.assertj.core.api.Assertions.*;

import java.time.Instant;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DuplicateKeyException;

import com.ssafy.etf.support.DbTest;

/**
 * 계정 저장의 DB 제약 (MVP-A01). 동시에 같은 값이 들어와도 DB가 막는다 (BE 컨벤션 5절 데이터 검증).
 */
@DbTest
class MemberMapperTest {

	private static final Instant NOW = Instant.parse("2026-12-07T00:00:00Z");

	@Autowired
	private MemberMapper memberMapper;

	@Autowired
	private FollowMapper followMapper;

	@Test
	@DisplayName("대소문자가 다른 이메일로 찾아도 정규화한 값으로 같은 이메일 계정을 찾는다")
	void findsLocalAccountByNormalizedEmail() {
		long memberId = insertMember("투자자1");
		memberMapper.insertLocalAccount(memberId, Email.of("User@Example.com").value(), "hash", NOW);

		assertThat(memberMapper.findLocalAccountByEmail(Email.of(" user@EXAMPLE.com ").value()))
			.hasValueSatisfying(account -> assertThat(account.memberId()).isEqualTo(memberId));
	}

	@Test
	@DisplayName("같은 이메일의 이메일 계정은 하나만 만들어진다")
	void rejectsSecondLocalAccountWithSameEmail() {
		memberMapper.insertLocalAccount(insertMember("투자자1"), "user@example.com", "hash", NOW);
		long other = insertMember("투자자2");

		assertThatThrownBy(() -> memberMapper.insertLocalAccount(other, "user@example.com", "hash", NOW))
			.isInstanceOf(DuplicateKeyException.class);
	}

	@Test
	@DisplayName("같은 회원번호의 카카오 계정은 하나만 만들어진다")
	void rejectsSecondKakaoAccountWithSameUserId() {
		memberMapper.insertSocialAccount(insertMember("투자자1"), SocialProvider.KAKAO, "1234567890", NOW);
		long other = insertMember("투자자2");

		assertThatThrownBy(() -> memberMapper.insertSocialAccount(other, SocialProvider.KAKAO, "1234567890", NOW))
			.isInstanceOf(DuplicateKeyException.class);
	}

	@Test
	@DisplayName("Etf가 있으면 etf는 중복이고 DB도 막는다")
	void treatsNicknameCaseInsensitively() {
		insertMember("Etf");

		assertThat(memberMapper.existsByNickname("etf")).isTrue();
		assertThat(memberMapper.existsByNickname("etf2")).isFalse();
		assertThatThrownBy(() -> insertMember("etf")).isInstanceOf(DuplicateKeyException.class);
	}

	@Test
	@DisplayName("내 정보는 이메일 계정이면 EMAIL과 이메일, 카카오 계정이면 KAKAO와 빈 이메일이다")
	void findsMyInfoWithLoginType() {
		long emailMember = insertMember("메일회원");
		memberMapper.insertLocalAccount(emailMember, "user@example.com", "hash", NOW);
		long kakaoMember = insertMember("카카오회원");
		memberMapper.insertSocialAccount(kakaoMember, SocialProvider.KAKAO, "1234567890", NOW);

		assertThat(memberMapper.findMyInfo(emailMember))
			.contains(new MyInfo(emailMember, "메일회원", LoginType.EMAIL, "user@example.com", 0, 0));
		assertThat(memberMapper.findMyInfo(kakaoMember))
			.contains(new MyInfo(kakaoMember, "카카오회원", LoginType.KAKAO, null, 0, 0));
		assertThat(memberMapper.findMyInfo(-1L)).isEmpty();
		assertThat(memberMapper.findMyInfo(insertMember("계정없음"))).isEmpty();
	}

	@Test
	@DisplayName("내 정보에 회원 ID와 내 팔로워 수·팔로잉 수가 담긴다")
	void findsMyInfoWithFollowCounts() {
		long me = insertMember("내정보회원");
		memberMapper.insertLocalAccount(me, "me@example.com", "hash", NOW);
		long follower1 = insertMember("회원가");
		long follower2 = insertMember("회원나");
		followMapper.insertFollow(follower1, me, NOW);
		followMapper.insertFollow(follower2, me, NOW);
		followMapper.insertFollow(me, follower1, NOW);

		assertThat(memberMapper.findMyInfo(me))
			.contains(new MyInfo(me, "내정보회원", LoginType.EMAIL, "me@example.com", 2, 1));
	}

	@Test
	@DisplayName("닉네임을 바꾸면 내 정보가 새 닉네임을 준다")
	void updatesNickname() {
		long me = insertMember("예전닉네임");
		memberMapper.insertLocalAccount(me, "me@example.com", "hash", NOW);

		assertThat(memberMapper.updateNickname(me, "새닉네임", NOW)).isEqualTo(1);

		assertThat(memberMapper.findMyInfo(me))
			.hasValueSatisfying(info -> assertThat(info.nickname()).isEqualTo("새닉네임"));
	}

	@Test
	@DisplayName("없는 회원의 닉네임을 바꾸면 바뀐 행이 없다")
	void updatesNoRowForMissingMember() {
		assertThat(memberMapper.updateNickname(-1L, "새닉네임", NOW)).isZero();
	}

	@Test
	@DisplayName("내 닉네임 Etf는 영문 대소문자만 바꿔 ETF로 저장된다")
	void allowsCaseOnlyNicknameChange() {
		long me = insertMember("Etf");

		assertThat(memberMapper.existsByNicknameOfOtherMember("ETF", me)).isFalse();
		assertThat(memberMapper.updateNickname(me, "ETF", NOW)).isEqualTo(1);
	}

	@Test
	@DisplayName("다른 회원의 닉네임 Etf로는 대소문자가 달라도 바꿀 수 없다")
	void rejectsNicknameOfOtherMember() {
		insertMember("Etf");
		long me = insertMember("투자자1");

		assertThat(memberMapper.existsByNicknameOfOtherMember("etf", me)).isTrue();
		assertThatThrownBy(() -> memberMapper.updateNickname(me, "etf", NOW))
			.isInstanceOf(DuplicateKeyException.class);
	}

	@Test
	@DisplayName("닉네임을 바꾸면 바꾸기 전 닉네임은 바로 다른 회원이 쓸 수 있다")
	void releasesPreviousNickname() {
		long me = insertMember("예전닉네임");
		memberMapper.updateNickname(me, "새닉네임", NOW);

		assertThat(memberMapper.existsByNickname("예전닉네임")).isFalse();
		long other = insertMember("예전닉네임");
		assertThat(other).isNotEqualTo(me);
	}

	private long insertMember(String nickname) {
		NewMemberRow row = new NewMemberRow(nickname, MemberRole.USER, "2026-12-01", NOW);
		memberMapper.insertMember(row);
		return row.getId();
	}
}
