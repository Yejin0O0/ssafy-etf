package com.ssafy.etf.member;

import java.time.Instant;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

@Mapper
public interface MemberWithdrawalMapper {
	/** 잠그지 않고 읽는다. 탈퇴 비밀번호 확인이 쓴다 */
	WithdrawalAccount findAccount(long memberId);

	WithdrawalAccount findAccountForUpdate(long memberId);

	Long findKakaoMemberIdForUpdate(
		@Param("kakaoUserId")
		String kakaoUserId,
		@Param("linkedBefore")
		Instant linkedBefore);

	void deleteEmailVerification(String email);

	void deleteMember(long memberId);
}
