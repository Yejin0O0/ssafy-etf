package com.ssafy.etf.member;

import org.apache.ibatis.annotations.Mapper;

@Mapper
public interface MemberWithdrawalMapper {
	WithdrawalAccount findEmailAccountForUpdate(long memberId);

	void deleteEmailVerification(String email);

	void deleteLoginFailure(String email);

	void deleteMember(long memberId);
}
