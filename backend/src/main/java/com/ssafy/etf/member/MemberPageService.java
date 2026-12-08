package com.ssafy.etf.member;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.ssafy.etf.global.exception.BusinessException;

@Service
@Transactional(readOnly = true)
public class MemberPageService {

	private final MemberPageMapper mapper;

	public MemberPageService(MemberPageMapper mapper) {
		this.mapper = mapper;
	}

	public MemberPageResponse getMember(long memberId, Long viewerId) {
		MemberPageRow row = requireMember(memberId);
		Boolean following = viewerId == null || viewerId == memberId ? null
			: mapper.isFollowing(viewerId, memberId);
		return new MemberPageResponse(row.memberId(), row.nickname(), row.profileType(), row.followerCount(),
			row.followingCount(), following);
	}

	public MemberPageRow requireMember(long memberId) {
		return mapper.findMember(memberId)
			.orElseThrow(() -> new BusinessException(MemberErrorCode.MEMBER_NOT_FOUND, "회원이 없습니다."));
	}
}
