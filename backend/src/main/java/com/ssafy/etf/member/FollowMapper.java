package com.ssafy.etf.member;

import java.time.Instant;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

/**
 * 팔로우 테이블 (MVP-C18). SQL은 {@code mapper/FollowMapper.xml}에 있다.
 */
@Mapper
public interface FollowMapper {

	/**
	 * 팔로우를 저장한다. 이미 있으면 아무것도 바꾸지 않는다(처음 팔로우한 시각을 둔다).
	 * 회원이 없으면(탈퇴 등) FK 위반으로 {@code DataIntegrityViolationException}
	 */
	void insertFollow(
		@Param("followerId")
		long followerId,
		@Param("followeeId")
		long followeeId,
		@Param("createdAt")
		Instant createdAt);

	/** 행이 없어도 오류가 아니다 */
	void deleteFollow(
		@Param("followerId")
		long followerId,
		@Param("followeeId")
		long followeeId);

	/** 이 회원을 팔로우하는 회원 수 */
	long countFollowers(long memberId);

	/** 이 회원이 팔로우하는 회원 수 */
	long countFollowings(long memberId);
}
