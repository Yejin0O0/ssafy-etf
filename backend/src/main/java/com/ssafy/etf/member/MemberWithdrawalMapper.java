package com.ssafy.etf.member;

import java.time.Instant;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

@Mapper
public interface MemberWithdrawalMapper {
	WithdrawalAccount findAccountForUpdate(long memberId);

	Long findKakaoMemberIdForUpdate(
		@Param("kakaoUserId")
		String kakaoUserId,
		@Param("linkedBefore")
		Instant linkedBefore);

	void deleteEmailVerification(String email);

	void deleteLoginFailure(String email);

	void deleteMember(long memberId);
}
