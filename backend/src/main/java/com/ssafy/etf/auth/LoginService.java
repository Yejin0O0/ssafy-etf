package com.ssafy.etf.auth;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;

import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import com.ssafy.etf.global.exception.BusinessException;
import com.ssafy.etf.member.Email;
import com.ssafy.etf.member.LocalAccount;
import com.ssafy.etf.member.MemberMapper;

/**
 * 이메일 로그인과 로그인 잠금 (MVP-A02, 인증 설계 04). 탈퇴 확인 비밀번호(MVP-A06)도 같은 잠금으로 센다.
 */
@Service
public class LoginService {

	static final int MAX_FAILURES = 5;
	static final Duration LOCK_DURATION = Duration.ofMinutes(10);
	static final Duration FAILURE_RETENTION = Duration.ofDays(1);

	private final MemberMapper memberMapper;
	private final LoginFailureMapper loginFailureMapper;
	private final PasswordEncoder passwordEncoder;
	private final LoginTokenService loginTokenService;
	private final Clock clock;
	/** 계정이 없을 때도 비밀번호를 한 번 비교해, 응답 시간으로 가입 여부가 드러나지 않게 한다 */
	private final String nonMemberPasswordHash;

	public LoginService(MemberMapper memberMapper, LoginFailureMapper loginFailureMapper,
		PasswordEncoder passwordEncoder, LoginTokenService loginTokenService, Clock clock) {
		this.memberMapper = memberMapper;
		this.loginFailureMapper = loginFailureMapper;
		this.passwordEncoder = passwordEncoder;
		this.loginTokenService = loginTokenService;
		this.clock = clock;
		this.nonMemberPasswordHash = passwordEncoder.encode("not-a-member-password");
	}

	/**
	 * 이메일 계정으로 로그인하고 새 로그인 묶음의 토큰을 준다. 잠금은 가입 여부와 관계없이 정규화한 이메일로 센다.
	 * 같은 이메일의 시도는 {@code login_failure} 행 잠금으로 줄 세워, 동시에 보내도 5번을 넘겨 비교하지 않는다.
	 * 실패 기록은 오류를 던져도 남겨야 하므로 롤백하지 않는다.
	 *
	 * @throws BusinessException {@code AUTH_LOGIN_FAILED} 또는 {@code AUTH_LOGIN_LOCKED}
	 */
	@Transactional(noRollbackFor = BusinessException.class)
	public LoginTokens login(String rawEmail, String password) {
		Email email = Email.of(rawEmail);
		LoginFailure failure = lockFailure(email);
		// 같은 이메일의 다른 요청이 행을 잡고 있었으면 기다린 만큼 지났으므로, 잠금을 얻은 뒤의 시각으로 판단한다
		Instant now = clock.instant();
		if (failure.isLocked(now)) {
			throw new BusinessException(AuthErrorCode.AUTH_LOGIN_LOCKED, "로그인 시도가 많아 잠긴 이메일입니다.");
		}
		Optional<LocalAccount> account = memberMapper.findLocalAccountByEmail(email.value());
		String passwordHash = account.map(LocalAccount::passwordHash).orElse(nonMemberPasswordHash);
		if (!passwordEncoder.matches(password, passwordHash) || account.isEmpty()) {
			recordFailure(email, failure, now);
			throw new BusinessException(AuthErrorCode.AUTH_LOGIN_FAILED, "이메일 또는 비밀번호가 맞지 않습니다.");
		}
		loginFailureMapper.delete(email.value());
		return loginTokenService.issue(account.get().memberId(), account.get().role());
	}

	/**
	 * 로그인이 아닌 곳의 비밀번호 확인을 로그인 잠금과 같은 기록으로 센다. 회원 탈퇴(MVP-A06)가 쓴다.
	 * 잠겨 있으면 비밀번호를 비교하지 않고, 틀리면 실패 횟수를 늘려 5번째에 잠그고, 맞으면 실패 기록을 지운다.
	 * 부른 트랜잭션 안에서 {@code login_failure} 행을 잠가 같은 이메일의 로그인과 줄 세운다.
	 * 실패 기록이 남도록 부른 쪽은 오류를 던져도 롤백하지 않아야 한다.
	 * 부른 트랜잭션은 회원·계정 행을 잠그지 않아야 한다. 로그인은 이 행을 잡은 채 회원 행(로그인 묶음의 FK)을 기다리므로 교착한다.
	 *
	 * @param passwordHash 그 이메일 계정의 저장된 비밀번호 해시
	 */
	@Transactional(propagation = Propagation.MANDATORY)
	public PasswordAttempt confirmPassword(Email email, String password, String passwordHash) {
		LoginFailure failure = lockFailure(email);
		Instant now = clock.instant();
		if (failure.isLocked(now)) {
			return PasswordAttempt.LOCKED;
		}
		if (!passwordEncoder.matches(password, passwordHash)) {
			recordFailure(email, failure, now);
			return PasswordAttempt.MISMATCH;
		}
		loginFailureMapper.delete(email.value());
		return PasswordAttempt.MATCHED;
	}

	/**
	 * 같은 이메일의 시도를 줄 세우려고 실패 기록 행을 만들고 잠근다. 행을 기다릴 수 있으므로 부른 쪽은 돌아온 뒤에 현재 시각을 읽는다.
	 */
	private LoginFailure lockFailure(Email email) {
		loginFailureMapper.insertIfAbsent(email.value(), clock.instant());
		return loginFailureMapper.findForUpdate(email.value());
	}

	/** 실패 횟수를 늘리고 5번째면 10분 잠근다 */
	private void recordFailure(Email email, LoginFailure failure, Instant now) {
		int failCount = failure.nextFailCount(now);
		Instant lockedUntil = failCount >= MAX_FAILURES ? now.plus(LOCK_DURATION) : null;
		loginFailureMapper.updateFailure(email.value(), failCount, lockedUntil, now);
	}

	/**
	 * 이메일의 실패 횟수와 잠금을 지운다. 비밀번호 재설정(MVP-A04)이 쓴다.
	 */
	@Transactional
	public void unlock(Email email) {
		loginFailureMapper.delete(email.value());
	}

	/**
	 * 하루 한 번 정리 (ERD 1. 인증). 마지막 실패에서 하루가 지난 기록을 지운다. 잠금은 10분이라 이미 풀려 있다.
	 */
	@Transactional
	public void cleanUp() {
		loginFailureMapper.deleteFailedBefore(clock.instant().minus(FAILURE_RETENTION));
	}
}
