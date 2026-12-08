package com.ssafy.etf.member;

import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.ssafy.etf.community.PostListResponse;
import com.ssafy.etf.community.PostService;
import com.ssafy.etf.global.exception.BusinessException;
import com.ssafy.etf.global.pagination.PageInfo;

@Service
@Transactional(readOnly = true)
public class MemberPageService {

	private final MemberPageMapper mapper;
	private final MemberMapper memberMapper;
	private final FollowMapper followMapper;
	private final PostService postService;

	public MemberPageService(MemberPageMapper mapper, MemberMapper memberMapper, FollowMapper followMapper,
		PostService postService) {
		this.mapper = mapper;
		this.memberMapper = memberMapper;
		this.followMapper = followMapper;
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
		requireExists(memberId);
		return postService.getMemberPosts(memberId, page, size);
	}

	/**
	 * 이 회원을 팔로우하는 회원 (MVP-C19). 회원 확인과 목록·개수를 한 트랜잭션에서 읽는다.
	 * 개수를 먼저 세고, 범위를 넘은 페이지는 목록 쿼리를 보내지 않는다.
	 */
	public FollowMemberListResponse getFollowers(long memberId, int page, int size) {
		requireExists(memberId);
		long total = followMapper.countFollowers(memberId);
		long offset = (long)page * size;
		List<FollowMemberRow> rows = offset < total ? mapper.findFollowers(memberId, offset, size) : List.of();
		return toResponse(rows, page, size, total);
	}

	/** 이 회원이 팔로우하는 회원 (MVP-C19). */
	public FollowMemberListResponse getFollowings(long memberId, int page, int size) {
		requireExists(memberId);
		long total = followMapper.countFollowings(memberId);
		long offset = (long)page * size;
		List<FollowMemberRow> rows = offset < total ? mapper.findFollowings(memberId, offset, size) : List.of();
		return toResponse(rows, page, size, total);
	}

	private static FollowMemberListResponse toResponse(List<FollowMemberRow> rows, int page, int size,
		long totalCount) {
		List<FollowMemberItem> items = rows.stream()
			.map(row -> new FollowMemberItem(row.memberId(), row.nickname(), row.profileType()))
			.toList();
		return new FollowMemberListResponse(items,
			new PageInfo(page, size, ((long)page + 1) * size < totalCount, totalCount));
	}

	private void requireExists(long memberId) {
		// 회원 존재 판정은 팔로우와 같은 MemberMapper.existsById 하나로 둔다
		if (!memberMapper.existsById(memberId)) {
			throw notFound();
		}
	}

	private MemberPageRow requireMember(long memberId) {
		return mapper.findMember(memberId).orElseThrow(MemberPageService::notFound);
	}

	private static BusinessException notFound() {
		return new BusinessException(MemberErrorCode.MEMBER_NOT_FOUND, "회원이 없습니다.");
	}
}
