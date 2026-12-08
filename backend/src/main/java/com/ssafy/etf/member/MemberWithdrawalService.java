package com.ssafy.etf.member;

import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.ssafy.etf.global.exception.BusinessException;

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
			throw new BusinessException(MemberErrorCode.MEMBER_WITHDRAWAL_NOT_EMAIL_ACCOUNT,
				"탈퇴할 이메일 계정을 확인할 수 없습니다.");
		}
		// 형식 검증(누락·길이)은 컨트롤러의 Bean Validation이 INVALID_INPUT으로 먼저 거절한다.
		if (password == null || !passwordEncoder.matches(password, account.passwordHash())) {
			throw new BusinessException(MemberErrorCode.MEMBER_WITHDRAWAL_PASSWORD_MISMATCH, "비밀번호가 맞지 않습니다.");
		}
		mapper.deleteEmailVerification(account.email());
		mapper.deleteLoginFailure(account.email());
		mapper.deleteMember(memberId);
	}
}
