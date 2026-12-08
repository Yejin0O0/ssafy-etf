package com.ssafy.etf.member;

import java.util.Optional;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

@Mapper
public interface MemberPageMapper {

	Optional<MemberPageRow> findMember(long memberId);

	boolean isFollowing(
		@Param("viewerId")
		long viewerId,
		@Param("memberId")
		long memberId);
}
