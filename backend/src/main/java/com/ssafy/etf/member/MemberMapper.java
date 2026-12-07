package com.ssafy.etf.member;

import java.time.Instant;
import java.util.Optional;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

@Mapper
public interface MemberMapper {

	void insertMember(NewMemberRow row);

	void insertLocalAccount(
		@Param("memberId")
		long memberId,
		@Param("email")
		String email,
		@Param("passwordHash")
		String passwordHash,
		@Param("createdAt")
		Instant createdAt);

	void insertSocialAccount(
		@Param("memberId")
		long memberId,
		@Param("provider")
		SocialProvider provider,
		@Param("providerUserId")
		String providerUserId,
		@Param("createdAt")
		Instant createdAt);

	boolean existsLocalAccountByEmail(String email);

	/** 영문 대소문자를 무시하고 비교한다(칼럼 정렬 규칙). */
	boolean existsNickname(String nickname);

	Optional<Long> findMemberIdBySocialAccount(
		@Param("provider")
		SocialProvider provider,
		@Param("providerUserId")
		String providerUserId);

	MemberProfile findProfile(long memberId);
}
