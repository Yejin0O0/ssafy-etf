package com.ssafy.etf.member;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.BDDMockito.*;

import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.ssafy.etf.community.PostListResponse;
import com.ssafy.etf.community.PostService;
import com.ssafy.etf.global.exception.BusinessException;
import com.ssafy.etf.global.pagination.PageInfo;

class MemberPageServiceTest {

	private final MemberPageMapper mapper = mock(MemberPageMapper.class);
	private final MemberMapper memberMapper = mock(MemberMapper.class);
	private final FollowMapper followMapper = mock(FollowMapper.class);
	private final PostService postService = mock(PostService.class);
	private final MemberPageService service = new MemberPageService(mapper, memberMapper, followMapper, postService);

	@Test
	@DisplayName("비회원과 본인은 팔로우 여부가 null이고 공개 정보만 받는다")
	void publicAndOwnerViews() {
		given(mapper.findMember(2L)).willReturn(Optional.of(new MemberPageRow(2L, "테스트회원", null, 3L, 4L)));
		assertThat(service.getMember(2L, null)).isEqualTo(new MemberPageResponse(2L, "테스트회원", null, 3L, 4L, null));
		assertThat(service.getMember(2L, 2L).following()).isNull();
		then(mapper).should(never()).isFollowing(anyLong(), anyLong());
	}

	@Test
	@DisplayName("다른 회원에게는 실제 팔로우 여부를 준다")
	void followingForOtherMember() {
		given(mapper.findMember(2L)).willReturn(Optional.of(new MemberPageRow(2L, "테스트회원", "S-M-I", 3L, 4L)));
		given(mapper.isFollowing(1L, 2L)).willReturn(true);
		assertThat(service.getMember(2L, 1L).following()).isTrue();
		assertThat(service.getMember(2L, 1L).profileType()).isEqualTo("S-M-I");
	}

	@Test
	@DisplayName("없거나 탈퇴한 회원은 MEMBER_NOT_FOUND다")
	void missingMember() {
		given(mapper.findMember(99L)).willReturn(Optional.empty());
		BusinessException ex = catchThrowableOfType(BusinessException.class, () -> service.getMember(99L, null));
		assertThat(ex.getErrorCode()).isEqualTo(MemberErrorCode.MEMBER_NOT_FOUND);
	}

	@Test
	@DisplayName("회원 글 목록은 회원을 확인한 뒤 조회한다")
	void memberPostsAfterMemberCheck() {
		PostListResponse posts = new PostListResponse(List.of(), new PageInfo(0, 10, false, 0L));
		given(memberMapper.existsById(2L)).willReturn(true);
		given(postService.getMemberPosts(2L, 0, 10)).willReturn(posts);
		assertThat(service.getMemberPosts(2L, 0, 10)).isSameAs(posts);
		then(mapper).should(never()).findMember(anyLong());
	}

	@Test
	@DisplayName("없거나 탈퇴한 회원의 글 목록은 MEMBER_NOT_FOUND이고 글을 조회하지 않는다")
	void missingMemberPosts() {
		given(memberMapper.existsById(99L)).willReturn(false);
		BusinessException ex = catchThrowableOfType(BusinessException.class, () -> service.getMemberPosts(99L, 0, 10));
		assertThat(ex.getErrorCode()).isEqualTo(MemberErrorCode.MEMBER_NOT_FOUND);
		then(postService).shouldHaveNoInteractions();
	}

	@Test
	@DisplayName("팔로워 21명의 1페이지는 20명과 다음 페이지 있음, 2페이지는 1명과 다음 페이지 없음이다")
	void followerPages() {
		given(memberMapper.existsById(2L)).willReturn(true);
		given(followMapper.countFollowers(2L)).willReturn(21L);
		given(mapper.findFollowers(2L, 0L, 20)).willReturn(List.of(new FollowMemberRow(5L, "테스트회원", null)));
		given(mapper.findFollowers(2L, 20L, 20)).willReturn(List.of(new FollowMemberRow(3L, "테스트회원2", "S-M-I")));
		FollowMemberListResponse first = service.getFollowers(2L, 0, 20);
		assertThat(first.page()).isEqualTo(new PageInfo(0, 20, true, 21L));
		assertThat(first.items()).containsExactly(new FollowMemberItem(5L, "테스트회원", null));
		FollowMemberListResponse second = service.getFollowers(2L, 1, 20);
		assertThat(second.page()).isEqualTo(new PageInfo(1, 20, false, 21L));
		assertThat(second.items()).containsExactly(new FollowMemberItem(3L, "테스트회원2", "S-M-I"));
	}

	@Test
	@DisplayName("팔로잉 목록은 팔로잉 수와 팔로잉 행으로 만든다")
	void followingPage() {
		given(memberMapper.existsById(2L)).willReturn(true);
		given(followMapper.countFollowings(2L)).willReturn(1L);
		given(mapper.findFollowings(2L, 0L, 20)).willReturn(List.of(new FollowMemberRow(4L, "테스트회원", null)));
		FollowMemberListResponse result = service.getFollowings(2L, 0, 20);
		assertThat(result.page()).isEqualTo(new PageInfo(0, 20, false, 1L));
		assertThat(result.items()).extracting(FollowMemberItem::memberId).containsExactly(4L);
		then(mapper).should(never()).findFollowers(anyLong(), anyLong(), anyInt());
	}

	@Test
	@DisplayName("없거나 탈퇴한 회원의 팔로워·팔로잉 목록은 MEMBER_NOT_FOUND이고 목록을 조회하지 않는다")
	void missingMemberFollowLists() {
		given(memberMapper.existsById(99L)).willReturn(false);
		assertThat(catchThrowableOfType(BusinessException.class, () -> service.getFollowers(99L, 0, 20))
			.getErrorCode()).isEqualTo(MemberErrorCode.MEMBER_NOT_FOUND);
		assertThat(catchThrowableOfType(BusinessException.class, () -> service.getFollowings(99L, 0, 20))
			.getErrorCode()).isEqualTo(MemberErrorCode.MEMBER_NOT_FOUND);
		then(followMapper).shouldHaveNoInteractions();
		then(mapper).should(never()).findFollowers(anyLong(), anyLong(), anyInt());
		then(mapper).should(never()).findFollowings(anyLong(), anyLong(), anyInt());
	}

	@Test
	@DisplayName("범위를 넘은 페이지와 팔로워·팔로잉이 없는 회원은 목록을 조회하지 않고 빈 목록이다")
	void outOfRangeFollowPageSkipsList() {
		given(memberMapper.existsById(2L)).willReturn(true);
		given(followMapper.countFollowers(2L)).willReturn(21L);
		given(followMapper.countFollowings(2L)).willReturn(0L);
		FollowMemberListResponse followers = service.getFollowers(2L, 2, 20);
		assertThat(followers.items()).isEmpty();
		assertThat(followers.page()).isEqualTo(new PageInfo(2, 20, false, 21));
		assertThat(service.getFollowings(2L, 0, 20).items()).isEmpty();
		then(mapper).should(never()).findFollowers(anyLong(), anyLong(), anyInt());
		then(mapper).should(never()).findFollowings(anyLong(), anyLong(), anyInt());
	}
}
