package com.ssafy.etf.member;

import java.util.List;
import java.util.Optional;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

@Mapper
public interface MemberPageMapper {

	Optional<MemberPageRow> findMember(long memberId);

	/** 글 목록처럼 팔로우 수가 필요 없는 조회에서 회원이 있는지만 본다. */
	boolean existsMember(long memberId);

	boolean isFollowing(
		@Param("viewerId")
		long viewerId,
		@Param("memberId")
		long memberId);

	/** 이 회원을 팔로우하는 회원. 팔로우 시각 내림차순, 같으면 회원 ID 내림차순 (MVP-C19) */
	List<FollowMemberRow> findFollowers(
		@Param("memberId")
		long memberId,
		@Param("offset")
		long offset,
		@Param("size")
		int size);

	/** 이 회원이 팔로우하는 회원. 정렬은 {@link #findFollowers}와 같다 */
	List<FollowMemberRow> findFollowings(
		@Param("memberId")
		long memberId,
		@Param("offset")
		long offset,
		@Param("size")
		int size);
}
