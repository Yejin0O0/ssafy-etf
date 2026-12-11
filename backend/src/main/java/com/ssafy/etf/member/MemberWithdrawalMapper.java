package com.ssafy.etf.member;

import org.apache.ibatis.annotations.Mapper;

@Mapper
public interface MemberWithdrawalMapper {
	WithdrawalAccount findAccountForUpdate(long memberId);

	Long findKakaoMemberIdForUpdate(String kakaoUserId);

	void deleteEmailVerification(String email);

	void deleteLoginFailure(String email);

	void deleteMember(long memberId);
}
