package com.ssafy.etf.member;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.BDDMockito.*;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;

import com.ssafy.etf.global.exception.BusinessException;

/**
 * 팔로우·언팔로우의 업무 규칙 (MVP-C18).
 */
class FollowServiceTest {

	private static final Instant NOW = Instant.parse("2026-12-08T00:00:00Z");

	private FollowMapper followMapper;
	private MemberMapper memberMapper;
	private FollowService followService;

	@BeforeEach
	void setUp() {
		followMapper = mock(FollowMapper.class);
		memberMapper = mock(MemberMapper.class);
		followService = new FollowService(followMapper, memberMapper, Clock.fixed(NOW, ZoneOffset.UTC));
	}

	@Test
	@DisplayName("자기 자신을 팔로우하면 FOLLOW_SELF_NOT_ALLOWED이고 저장하지 않는다")
	void rejectsSelfFollow() {
		BusinessException ex = catchThrowableOfType(BusinessException.class, () -> followService.follow(1L, 1L));

		assertThat(ex.getErrorCode()).isEqualTo(MemberErrorCode.FOLLOW_SELF_NOT_ALLOWED);
		then(followMapper).shouldHaveNoInteractions();
	}

	@Test
	@DisplayName("자기 자신을 언팔로우해도 FOLLOW_SELF_NOT_ALLOWED다")
	void rejectsSelfUnfollow() {
		BusinessException ex = catchThrowableOfType(BusinessException.class, () -> followService.unfollow(1L, 1L));

		assertThat(ex.getErrorCode()).isEqualTo(MemberErrorCode.FOLLOW_SELF_NOT_ALLOWED);
		then(followMapper).shouldHaveNoInteractions();
	}

	@Test
	@DisplayName("대상 확인 뒤 저장 전에 대상이 탈퇴해 FK 위반이 나면 MEMBER_NOT_FOUND다")
	void treatsForeignKeyViolationAsMemberNotFound() {
		given(memberMapper.existsById(2L)).willReturn(true);
		willThrow(new DataIntegrityViolationException("fk")).given(followMapper).insertFollow(1L, 2L, NOW);

		BusinessException ex = catchThrowableOfType(BusinessException.class, () -> followService.follow(1L, 2L));

		assertThat(ex.getErrorCode()).isEqualTo(MemberErrorCode.MEMBER_NOT_FOUND);
		then(followMapper).should(never()).countFollowers(anyLong());
	}
}
