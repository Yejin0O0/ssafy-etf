package com.ssafy.etf.member;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.ssafy.etf.community.PostListResponse;
import com.ssafy.etf.community.PostService;
import com.ssafy.etf.global.exception.BusinessException;

@Service
@Transactional(readOnly = true)
public class MemberPageService {

	private final MemberPageMapper mapper;
	private final PostService postService;

	public MemberPageService(MemberPageMapper mapper, PostService postService) {
		this.mapper = mapper;
		this.postService = postService;
	}

	public MemberPageResponse getMember(long memberId, Long viewerId) {
		MemberPageRow row = requireMember(memberId);
		Boolean following = viewerId == null || viewerId == memberId ? null
			: mapper.isFollowing(viewerId, memberId);
		return new MemberPageResponse(row.memberId(), row.nickname(), row.profileType(), row.followerCount(),
			row.followingCount(), following);
	}

	/** 회원 확인과 글 목록·개수를 한 트랜잭션에서 읽어 같은 시점의 결과를 준다. */
	public PostListResponse getMemberPosts(long memberId, int page, int size) {
		if (!mapper.existsMember(memberId)) {
			throw notFound();
		}
		return postService.getMemberPosts(memberId, page, size);
	}

	private MemberPageRow requireMember(long memberId) {
		return mapper.findMember(memberId).orElseThrow(MemberPageService::notFound);
	}

	private static BusinessException notFound() {
		return new BusinessException(MemberErrorCode.MEMBER_NOT_FOUND, "회원이 없습니다.");
	}
}
