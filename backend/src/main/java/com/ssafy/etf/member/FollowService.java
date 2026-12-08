package com.ssafy.etf.member;

import java.time.Clock;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import com.ssafy.etf.global.exception.BusinessException;

/**
 * 팔로우·언팔로우 (MVP-C18). 같은 요청을 반복해도 결과가 같다. 수 제한이 없어 회원 행을 잠그지 않고,
 * 같은 팔로우가 동시에 들어와도 PK로 한 행만 남는다. 탈퇴하면 관계는 FK CASCADE로 지워진다(MVP-A06).
 * 응답의 팔로워 수가 먼저 커밋된 동시 팔로우까지 세도록 READ COMMITTED로 읽는다(REPEATABLE READ면 처음 읽은 스냅샷에 묶인다).
 */
@Service
public class FollowService {

	private final FollowMapper followMapper;
	private final MemberMapper memberMapper;
	private final Clock clock;

	public FollowService(FollowMapper followMapper, MemberMapper memberMapper, Clock clock) {
		this.followMapper = followMapper;
		this.memberMapper = memberMapper;
		this.clock = clock;
	}

	/**
	 * 팔로우한다. 이미 팔로우 중이면 그대로 성공한다.
	 *
	 * @throws BusinessException 자기 자신이면 {@code FOLLOW_SELF_NOT_ALLOWED}, 대상이 없거나 탈퇴했으면 {@code MEMBER_NOT_FOUND}
	 */
	@Transactional(isolation = Isolation.READ_COMMITTED)
	public FollowStatus follow(long followerId, long followeeId) {
		rejectSelf(followerId, followeeId);
		if (!memberMapper.existsById(followeeId)) {
			throw memberNotFound();
		}
		try {
			followMapper.insertFollow(followerId, followeeId, clock.instant());
		} catch (DataIntegrityViolationException ex) {
			// 확인한 뒤 저장 전에 대상(또는 요청한 회원)이 탈퇴했다
			throw new BusinessException(MemberErrorCode.MEMBER_NOT_FOUND, "팔로우할 회원이 없습니다.", ex);
		}
		return new FollowStatus(true, followMapper.countFollowers(followeeId));
	}

	/**
	 * 언팔로우한다. 팔로우하지 않았거나 대상이 탈퇴했어도 성공한다.
	 *
	 * @throws BusinessException 자기 자신이면 {@code FOLLOW_SELF_NOT_ALLOWED}
	 */
	@Transactional(isolation = Isolation.READ_COMMITTED)
	public FollowStatus unfollow(long followerId, long followeeId) {
		rejectSelf(followerId, followeeId);
		followMapper.deleteFollow(followerId, followeeId);
		return new FollowStatus(false, followMapper.countFollowers(followeeId));
	}

	private static void rejectSelf(long followerId, long followeeId) {
		if (followerId == followeeId) {
			throw new BusinessException(MemberErrorCode.FOLLOW_SELF_NOT_ALLOWED, "자기 자신은 팔로우할 수 없습니다.");
		}
	}

	private static BusinessException memberNotFound() {
		return new BusinessException(MemberErrorCode.MEMBER_NOT_FOUND, "팔로우할 회원이 없습니다.");
	}
}
