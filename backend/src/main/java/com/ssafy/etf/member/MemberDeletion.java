package com.ssafy.etf.member;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.ssafy.etf.auth.LoginService;
import com.ssafy.etf.auth.PasswordAttempt;
import com.ssafy.etf.global.exception.BusinessException;
import com.ssafy.etf.global.exception.CommonErrorCode;
import com.ssafy.etf.global.exception.FieldErrorResponse;

/**
 * 탈퇴할 회원의 비밀번호를 확인하고 국내 데이터를 한 트랜잭션으로 지운다 (MVP-A06). 외부 요청(카카오 연결 끊기)은 하지 않는다.
 * 계정·동의·로그인 family·Refresh·팔로우·관심 ETF·투자 성향 결과는 FK CASCADE로, 글·댓글 작성자와 테스트 응답 로그의
 * 회원 ID는 SET NULL로 함께 처리된다. 카카오 연결 끊기 알림(auth/12)도 이 삭제를 재사용한다.
 */
@Service
public class MemberDeletion {
	private static final String PASSWORD_REQUIRED = "이메일 계정은 비밀번호가 필요합니다.";

	private final MemberWithdrawalMapper mapper;
	private final LoginService login;

	public MemberDeletion(MemberWithdrawalMapper mapper, LoginService login) {
		this.mapper = mapper;
		this.login = login;
	}

	/**
	 * 탈퇴 1단계. 이메일 계정의 비밀번호를 로그인 잠금과 합쳐 세며 확인한다(MVP-A06). 카카오 계정은 확인 버튼으로 온 요청이라
	 * 비밀번호를 보지 않는다. 실패 기록은 오류를 던져도 남겨야 하므로 업무 오류로는 롤백하지 않는다.
	 * 로그인처럼 실패 기록 행만 잠그고 계정은 잠그지 않고 읽는다. 회원 행까지 잠그면 실패 기록 행을 잡고 회원 행(로그인 묶음의 FK)을
	 * 기다리는 로그인과 교착하므로, 삭제({@link #withdraw})는 이 트랜잭션이 끝난 뒤 따로 한다.
	 *
	 * @return 확인한 비밀번호 해시. 카카오 계정이면 {@code null}
	 */
	@Transactional(noRollbackFor = BusinessException.class)
	public String confirmPassword(long memberId, String password) {
		WithdrawalAccount account = mapper.findAccount(memberId);
		if (account == null) {
			throw new BusinessException(MemberErrorCode.MEMBER_NOT_FOUND, "탈퇴할 회원을 찾을 수 없습니다.");
		}
		if (account.email() == null) {
			return null;
		}
		verifyPassword(account, password);
		return account.passwordHash();
	}

	/**
	 * 탈퇴 2단계. 회원 행을 잠그고 지운다. 실패 기록 행은 잠그지 않는다.
	 * 이메일 계정은 1단계 뒤에 비밀번호가 바뀌었으면(재설정 등) 확인한 비밀번호가 더는 현재 비밀번호가 아니므로 지우지 않는다.
	 *
	 * @param confirmedPasswordHash {@link #confirmPassword}가 돌려준 해시
	 * @return 카카오 계정이면 카카오 회원번호. 커밋한 뒤 연결 끊기를 요청하는 데 쓴다
	 */
	@Transactional
	public Optional<String> withdraw(long memberId, String confirmedPasswordHash) {
		WithdrawalAccount account = mapper.findAccountForUpdate(memberId);
		if (account == null) {
			throw new BusinessException(MemberErrorCode.MEMBER_NOT_FOUND, "탈퇴할 회원을 찾을 수 없습니다.");
		}
		if (account.email() != null) {
			if (!account.passwordHash().equals(confirmedPasswordHash)) {
				throw new BusinessException(MemberErrorCode.MEMBER_WITHDRAWAL_PASSWORD_MISMATCH, "비밀번호가 맞지 않습니다.");
			}
			mapper.deleteEmailVerification(account.email());
		}
		mapper.deleteMember(memberId);
		return Optional.ofNullable(account.kakaoUserId());
	}

	/**
	 * 카카오 연결 끊기 알림(auth/12)으로 카카오 계정을 지운다. 카카오가 이미 연결을 끊었으므로 연결 끊기는 요청하지 않는다.
	 * 회원 행을 잠근 채 찾고 지워, 같은 회원의 앱 안 탈퇴·다른 알림과 겹쳐도 한 번만 지운다.
	 * 알림을 받은 뒤에 연결된 카카오 계정은 연결을 끊은 뒤 다시 가입한 계정이라 지우지 않는다. 처리가 늦어져도 새 계정을 지우지 않게 한다.
	 *
	 * @param linkedBefore 알림을 받은 시각. 이 시각 이전에 연결된 카카오 계정만 지운다
	 * @return 지웠으면 true. 없는 회원번호(이미 탈퇴함, 두 번째 알림 포함)이거나 알림 뒤에 다시 가입한 계정이면 false
	 */
	@Transactional
	public boolean deleteKakaoMember(String kakaoUserId, Instant linkedBefore) {
		Long memberId = mapper.findKakaoMemberIdForUpdate(kakaoUserId, linkedBefore);
		if (memberId == null) {
			return false;
		}
		mapper.deleteMember(memberId);
		return true;
	}

	private void verifyPassword(WithdrawalAccount account, String password) {
		// 길이 상한은 컨트롤러의 Bean Validation이 INVALID_INPUT으로 먼저 거절한다
		if (password == null || password.isBlank()) {
			throw new BusinessException(CommonErrorCode.INVALID_INPUT, PASSWORD_REQUIRED,
				Map.of(BusinessException.ERRORS,
					List.of(new FieldErrorResponse("password", "REQUIRED", PASSWORD_REQUIRED))));
		}
		// 맞으면 실패 기록도 지운다
		PasswordAttempt attempt = login.confirmPassword(Email.of(account.email()), password, account.passwordHash());
		if (attempt == PasswordAttempt.LOCKED) {
			throw new BusinessException(MemberErrorCode.MEMBER_WITHDRAWAL_LOCKED, "비밀번호를 여러 번 틀려 탈퇴 확인이 잠겼습니다.");
		}
		if (attempt == PasswordAttempt.MISMATCH) {
			throw new BusinessException(MemberErrorCode.MEMBER_WITHDRAWAL_PASSWORD_MISMATCH, "비밀번호가 맞지 않습니다.");
		}
	}
}
