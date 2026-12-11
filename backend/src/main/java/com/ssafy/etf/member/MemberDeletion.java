package com.ssafy.etf.member;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.ssafy.etf.global.exception.BusinessException;
import com.ssafy.etf.global.exception.CommonErrorCode;
import com.ssafy.etf.global.exception.FieldErrorResponse;

/**
 * 탈퇴할 회원의 국내 데이터를 한 트랜잭션으로 지운다 (MVP-A06). 외부 요청(카카오 연결 끊기)은 하지 않는다.
 * 계정·동의·로그인 family·Refresh·팔로우·관심 ETF·투자 성향 결과는 FK CASCADE로, 글·댓글 작성자와 테스트 응답 로그의
 * 회원 ID는 SET NULL로 함께 처리된다. 카카오 연결 끊기 알림(auth/12)도 이 삭제를 재사용한다.
 */
@Service
public class MemberDeletion {
	private static final String PASSWORD_REQUIRED = "이메일 계정은 비밀번호가 필요합니다.";

	private final MemberWithdrawalMapper mapper;
	private final PasswordEncoder passwordEncoder;

	public MemberDeletion(MemberWithdrawalMapper mapper, PasswordEncoder passwordEncoder) {
		this.mapper = mapper;
		this.passwordEncoder = passwordEncoder;
	}

	/**
	 * 이메일 계정은 비밀번호를 확인하고, 카카오 계정은 확인 버튼으로 온 요청이라 비밀번호를 보지 않는다.
	 *
	 * @return 카카오 계정이면 카카오 회원번호. 커밋한 뒤 연결 끊기를 요청하는 데 쓴다
	 */
	@Transactional
	public Optional<String> withdraw(long memberId, String password) {
		WithdrawalAccount account = mapper.findAccountForUpdate(memberId);
		if (account == null) {
			throw new BusinessException(MemberErrorCode.MEMBER_NOT_FOUND, "탈퇴할 회원을 찾을 수 없습니다.");
		}
		if (account.email() != null) {
			verifyPassword(account, password);
			mapper.deleteEmailVerification(account.email());
			mapper.deleteLoginFailure(account.email());
		}
		mapper.deleteMember(memberId);
		return Optional.ofNullable(account.kakaoUserId());
	}

	private void verifyPassword(WithdrawalAccount account, String password) {
		// 길이 상한은 컨트롤러의 Bean Validation이 INVALID_INPUT으로 먼저 거절한다
		if (password == null || password.isBlank()) {
			throw new BusinessException(CommonErrorCode.INVALID_INPUT, PASSWORD_REQUIRED,
				Map.of(BusinessException.ERRORS,
					List.of(new FieldErrorResponse("password", "REQUIRED", PASSWORD_REQUIRED))));
		}
		if (!passwordEncoder.matches(password, account.passwordHash())) {
			throw new BusinessException(MemberErrorCode.MEMBER_WITHDRAWAL_PASSWORD_MISMATCH, "비밀번호가 맞지 않습니다.");
		}
	}
}
