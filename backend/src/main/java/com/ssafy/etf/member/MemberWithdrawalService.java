package com.ssafy.etf.member;

import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.ssafy.etf.global.exception.BusinessException;
import com.ssafy.etf.global.exception.CommonErrorCode;

/** 이메일 계정 탈퇴. 카카오 unlink와 아직 없는 개인 데이터 저장소 연동은 후속 작업이다. */
@Service
public class MemberWithdrawalService {
	private final MemberWithdrawalMapper mapper;
	private final PasswordEncoder passwordEncoder;

	public MemberWithdrawalService(MemberWithdrawalMapper mapper, PasswordEncoder passwordEncoder) {
		this.mapper = mapper;
		this.passwordEncoder = passwordEncoder;
	}

	@Transactional
	public void withdraw(long memberId, String password) {
		WithdrawalAccount account = mapper.findEmailAccountForUpdate(memberId);
		if (account == null) {
			throw new BusinessException(CommonErrorCode.INVALID_INPUT, "탈퇴할 이메일 계정을 확인할 수 없습니다.");
		}
		if (password == null || password.isBlank() || password.length() > 64
			|| !passwordEncoder.matches(password, account.passwordHash())) {
			throw new BusinessException(CommonErrorCode.INVALID_INPUT, "비밀번호를 확인해 주세요.");
		}
		mapper.deleteEmailVerification(account.email());
		mapper.deleteLoginFailure(account.email());
		mapper.deleteMember(memberId);
	}
}
