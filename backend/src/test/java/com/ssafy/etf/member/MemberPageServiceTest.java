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
	private final PostService postService = mock(PostService.class);
	private final MemberPageService service = new MemberPageService(mapper, postService);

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
		given(mapper.findMember(2L)).willReturn(Optional.of(new MemberPageRow(2L, "테스트회원", null, 0L, 0L)));
		given(postService.getMemberPosts(2L, 0, 10)).willReturn(posts);
		assertThat(service.getMemberPosts(2L, 0, 10)).isSameAs(posts);
	}

	@Test
	@DisplayName("없거나 탈퇴한 회원의 글 목록은 MEMBER_NOT_FOUND이고 글을 조회하지 않는다")
	void missingMemberPosts() {
		given(mapper.findMember(99L)).willReturn(Optional.empty());
		BusinessException ex = catchThrowableOfType(BusinessException.class, () -> service.getMemberPosts(99L, 0, 10));
		assertThat(ex.getErrorCode()).isEqualTo(MemberErrorCode.MEMBER_NOT_FOUND);
		then(postService).shouldHaveNoInteractions();
	}
}
