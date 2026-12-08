package com.ssafy.etf.member;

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
}
