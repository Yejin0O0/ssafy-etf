package com.ssafy.etf.member;

import java.time.Instant;
import java.util.Optional;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

/**
 * 회원·계정 테이블. SQL은 {@code mapper/MemberMapper.xml}에 있다.
 */
@Mapper
public interface MemberMapper {

	/** 넣은 뒤 {@code row.id}가 채워진다. 닉네임이 겹치면(대소문자 무시) {@code DuplicateKeyException} */
	void insertMember(NewMemberRow row);

	/** 같은 이메일이 있으면 {@code DuplicateKeyException}. {@code email}은 정규화한 값이다 */
	void insertLocalAccount(
		@Param("memberId")
		long memberId,
		@Param("email")
		String email,
		@Param("passwordHash")
		String passwordHash,
		@Param("createdAt")
		Instant createdAt);

	/** 같은 제공자·회원번호가 있으면 {@code DuplicateKeyException} */
	void insertSocialAccount(
		@Param("memberId")
		long memberId,
		@Param("provider")
		SocialProvider provider,
		@Param("providerUserId")
		String providerUserId,
		@Param("createdAt")
		Instant createdAt);

	/** 영문 대소문자를 무시하고 본다 */
	boolean existsByNickname(String nickname);

	/** 영문 대소문자를 무시하고, {@code memberId} 회원 자신은 빼고 본다 (MVP-A11) */
	boolean existsByNicknameOfOtherMember(
		@Param("nickname")
		String nickname,
		@Param("memberId")
		long memberId);

	/**
	 * 닉네임을 바꾼다 (MVP-A11). 다른 회원과 겹치면(대소문자 무시) {@code DuplicateKeyException}.
	 *
	 * @return 바꾼 행 수. 회원이 없으면 0
	 */
	int updateNickname(
		@Param("memberId")
		long memberId,
		@Param("nickname")
		String nickname,
		@Param("updatedAt")
		Instant updatedAt);

	boolean existsLocalAccountByEmail(String email);

	/** 탈퇴한 회원은 행이 없어 {@code false}다 */
	boolean existsById(long memberId);

	Optional<LocalAccount> findLocalAccountByEmail(String email);

	Optional<MyInfo> findMyInfo(long memberId);

	Optional<KakaoMember> findKakaoMember(String kakaoUserId);
}
