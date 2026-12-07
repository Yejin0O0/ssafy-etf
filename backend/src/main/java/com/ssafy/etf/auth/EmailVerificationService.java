package com.ssafy.etf.auth;

import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.Map;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.ssafy.etf.global.exception.BusinessException;
import com.ssafy.etf.global.exception.CommonErrorCode;
import com.ssafy.etf.member.Email;
import com.ssafy.etf.member.MemberErrorCode;
import com.ssafy.etf.member.MemberMapper;

/**
 * 이메일 인증 코드 발송·확인과 가입용 인증 증표 (MVP-A01, 인증 설계 01).
 */
@Service
public class EmailVerificationService {

	static final Duration CODE_TTL = Duration.ofMinutes(10);
	static final Duration RESEND_INTERVAL = Duration.ofMinutes(1);
	static final int MAX_FAILURES = 5;
	static final Duration PROOF_TTL = Duration.ofMinutes(30);
	static final Duration RETENTION = Duration.ofDays(1);
	/** 코드가 틀렸을 때 응답 본문에 담는 남은 횟수 */
	static final String REMAINING_ATTEMPTS = "remainingAttempts";

	private static final SecureRandom RANDOM = new SecureRandom();
	private static final int PROOF_BYTES = 32;

	private final EmailVerificationMapper emailVerificationMapper;
	private final MemberMapper memberMapper;
	private final AuthMailSender mailSender;
	private final Clock clock;

	public EmailVerificationService(EmailVerificationMapper emailVerificationMapper, MemberMapper memberMapper,
		AuthMailSender mailSender, Clock clock) {
		this.emailVerificationMapper = emailVerificationMapper;
		this.memberMapper = memberMapper;
		this.mailSender = mailSender;
		this.clock = clock;
	}

	/**
	 * 6자리 숫자 코드를 메일로 보낸다. 이전 코드와 증표는 무효가 된다.
	 * 같은 이메일의 발송은 {@code email_verification} 행 잠금으로 줄 세워, 동시에 보내도 1분에 한 통만 간다.
	 * 메일은 트랜잭션 안에서 보낸다. 메일이 간 뒤 커밋이 실패하면 받은 코드는 쓸 수 없지만, 기록도 남지 않아 바로 다시 보낼 수 있다.
	 *
	 * @throws BusinessException 이메일 계정으로 가입한 이메일이면 {@code MEMBER_EMAIL_DUPLICATED}(메일을 보내지 않는다).
	 *     1분 안에 다시 보내면 {@code TOO_MANY_REQUESTS}(남은 초 {@code retryAfterSeconds}).
	 *     메일을 보내지 못하면 {@code EXTERNAL_SERVICE_ERROR}
	 */
	@Transactional
	public void send(String rawEmail) {
		Email email = Email.of(rawEmail);
		if (memberMapper.existsLocalAccountByEmail(email.value())) {
			throw new BusinessException(MemberErrorCode.MEMBER_EMAIL_DUPLICATED, "이미 가입한 이메일입니다.");
		}
		Instant now = clock.instant();
		emailVerificationMapper.insertIfAbsent(email.value());
		Duration untilResend = emailVerificationMapper.findForUpdate(email.value()).untilResend(now, RESEND_INTERVAL);
		if (!untilResend.isZero()) {
			long seconds = untilResend.plusNanos(999_999_999).toSeconds();
			throw new BusinessException(CommonErrorCode.TOO_MANY_REQUESTS, "1분 뒤에 다시 보낼 수 있습니다.",
				Map.of(BusinessException.RETRY_AFTER_SECONDS, seconds));
		}
		String code = newCode();
		emailVerificationMapper.overwriteCode(email.value(), SecretHash.of(code), now, now.plus(CODE_TTL));
		try {
			mailSender.sendVerificationCode(email, code);
		} catch (MailDeliveryException ex) {
			// 롤백해 새 코드 기록을 남기지 않는다. 그래야 1분을 기다리지 않고 바로 다시 보낼 수 있다
			throw new BusinessException(CommonErrorCode.EXTERNAL_SERVICE_ERROR, "인증 메일을 보내지 못했습니다.", ex);
		}
	}

	/**
	 * 코드를 확인하고 인증 증표를 준다. 틀린 횟수는 오류를 던져도 남겨야 하므로 롤백하지 않는다.
	 *
	 * @return 인증 증표 원문. 서버는 해시만 둔다
	 * @throws BusinessException 틀리면 {@code AUTH_VERIFICATION_CODE_MISMATCH}(남은 횟수 {@code remainingAttempts}).
	 *     만료, 5번째 오답, 다시 보내 무효가 된 코드, 이미 확인한 코드는 {@code AUTH_VERIFICATION_CODE_EXPIRED}
	 */
	@Transactional(noRollbackFor = BusinessException.class)
	public String confirm(String rawEmail, String code) {
		Email email = Email.of(rawEmail);
		Instant now = clock.instant();
		EmailVerification verification = emailVerificationMapper.findForUpdate(email.value());
		if (verification == null || !verification.isCodeUsable(now, MAX_FAILURES)) {
			throw codeExpired();
		}
		if (verification.matchesPreviousCode(code) && !verification.matchesCode(code)) {
			throw codeExpired();
		}
		if (!verification.matchesCode(code)) {
			int failCount = verification.failCount() + 1;
			emailVerificationMapper.updateFailCount(email.value(), failCount);
			if (failCount >= MAX_FAILURES) {
				throw codeExpired();
			}
			throw new BusinessException(AuthErrorCode.AUTH_VERIFICATION_CODE_MISMATCH, "인증 코드가 맞지 않습니다.",
				Map.of(REMAINING_ATTEMPTS, MAX_FAILURES - failCount));
		}
		String proof = newProof();
		emailVerificationMapper.markVerified(email.value(), now, SecretHash.of(proof), now.plus(PROOF_TTL));
		return proof;
	}

	/**
	 * 인증 증표를 쓴 것으로 적고 증표에 묶인 이메일을 준다. 이메일 가입(MVP-A01)이 가입 트랜잭션 안에서 부른다.
	 * 가입이 실패해 롤백되면 사용 기록도 사라지므로, 30분 안에 같은 증표로 다시 가입할 수 있다.
	 *
	 * @throws BusinessException 증표가 없거나, 만료됐거나, 이미 썼거나, 새 코드 발송으로 무효면
	 *     {@code AUTH_VERIFICATION_PROOF_EXPIRED}. 이유를 구분하지 않는다
	 */
	@Transactional
	public Email useProof(String proof) {
		Instant now = clock.instant();
		String email = proof == null || proof.isBlank() ? null
			: emailVerificationMapper.findEmailByProofHashForUpdate(SecretHash.of(proof));
		if (email == null || !emailVerificationMapper.findForUpdate(email).isProofUsable(now)) {
			throw new BusinessException(AuthErrorCode.AUTH_VERIFICATION_PROOF_EXPIRED, "인증 증표가 무효입니다.");
		}
		emailVerificationMapper.markProofUsed(email, now);
		return new Email(email);
	}

	/**
	 * 하루 한 번 정리 (ERD 2. 인증 보조). 코드와 증표가 만료된 지 하루가 지난 행을 지운다.
	 */
	@Transactional
	public void cleanUp() {
		emailVerificationMapper.deleteExpiredBefore(clock.instant().minus(RETENTION));
	}

	private static BusinessException codeExpired() {
		return new BusinessException(AuthErrorCode.AUTH_VERIFICATION_CODE_EXPIRED, "인증 코드가 만료됐거나 무효입니다.");
	}

	private static String newCode() {
		return "%06d".formatted(RANDOM.nextInt(1_000_000));
	}

	private static String newProof() {
		byte[] bytes = new byte[PROOF_BYTES];
		RANDOM.nextBytes(bytes);
		return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
	}
}
