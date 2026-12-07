package com.ssafy.etf.auth;

import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.ssafy.etf.global.exception.BusinessException;
import com.ssafy.etf.member.Email;
import com.ssafy.etf.member.MemberMapper;

/**
 * 이메일 인증 코드 발송·확인과 가입용 인증 증표 (MVP-A01, 인증 설계 01).
 */
@Service
public class EmailVerificationService {

	static final Duration CODE_TTL = Duration.ofMinutes(10);
	static final int MAX_FAILURES = 5;
	static final Duration PROOF_TTL = Duration.ofMinutes(30);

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
	 */
	@Transactional
	public void send(String rawEmail) {
		Email email = Email.of(rawEmail);
		Instant now = clock.instant();
		emailVerificationMapper.insertIfAbsent(email.value());
		emailVerificationMapper.findForUpdate(email.value());
		String code = newCode();
		emailVerificationMapper.overwriteCode(email.value(), SecretHash.of(code), now, now.plus(CODE_TTL));
		mailSender.sendVerificationCode(email, code);
	}

	/**
	 * 코드를 확인하고 인증 증표를 준다.
	 *
	 * @return 인증 증표 원문. 서버는 해시만 둔다
	 */
	@Transactional(noRollbackFor = BusinessException.class)
	public String confirm(String rawEmail, String code) {
		Email email = Email.of(rawEmail);
		Instant now = clock.instant();
		EmailVerification verification = emailVerificationMapper.findForUpdate(email.value());
		if (verification == null || !verification.isCodeUsable(now, MAX_FAILURES)) {
			throw codeExpired();
		}
		if (!verification.codeHash().equals(SecretHash.of(code))) {
			throw new BusinessException(AuthErrorCode.AUTH_VERIFICATION_CODE_MISMATCH, "인증 코드가 맞지 않습니다.");
		}
		String proof = newProof();
		emailVerificationMapper.markVerified(email.value(), now, SecretHash.of(proof), now.plus(PROOF_TTL));
		return proof;
	}

	public Email useProof(String proof) {
		throw new UnsupportedOperationException();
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
