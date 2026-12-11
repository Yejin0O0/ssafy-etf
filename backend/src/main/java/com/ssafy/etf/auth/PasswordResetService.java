package com.ssafy.etf.auth;

import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.concurrent.Executor;
import java.util.concurrent.RejectedExecutionException;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionOperations;

import com.ssafy.etf.global.exception.BusinessException;
import com.ssafy.etf.global.exception.CommonErrorCode;
import com.ssafy.etf.member.Email;
import com.ssafy.etf.member.PasswordRule;

/**
 * 비밀번호 찾기: 재설정 링크 메일과 비밀번호 재설정 (MVP-A04, 인증 설계 01).
 */
@Service
@EnableConfigurationProperties(PasswordResetProperties.class)
public class PasswordResetService {

	static final Duration TOKEN_TTL = Duration.ofMinutes(30);
	static final Duration RESEND_INTERVAL = Duration.ofMinutes(1);
	static final Duration RETENTION = Duration.ofDays(1);

	private static final Logger log = LoggerFactory.getLogger(PasswordResetService.class);
	private static final SecureRandom RANDOM = new SecureRandom();
	private static final int TOKEN_BYTES = 32;

	private final PasswordResetMapper passwordResetMapper;
	private final AuthMailSender mailSender;
	private final PasswordEncoder passwordEncoder;
	private final LoginTokenService loginTokenService;
	private final LoginService loginService;
	private final PasswordResetProperties properties;
	private final Clock clock;
	private final TransactionOperations transaction;
	private final Executor mailExecutor;

	public PasswordResetService(PasswordResetMapper passwordResetMapper, AuthMailSender mailSender,
		PasswordEncoder passwordEncoder, LoginTokenService loginTokenService, LoginService loginService,
		PasswordResetProperties properties, Clock clock, TransactionOperations transaction,
		@Qualifier(AuthMailConfig.EXECUTOR)
		Executor mailExecutor) {
		this.passwordResetMapper = passwordResetMapper;
		this.mailSender = mailSender;
		this.passwordEncoder = passwordEncoder;
		this.loginTokenService = loginTokenService;
		this.loginService = loginService;
		this.properties = properties;
		this.clock = clock;
		this.transaction = transaction;
		this.mailExecutor = mailExecutor;
	}

	/**
	 * 이메일 계정이 있으면 재설정 링크를 기록하고, 메일은 기록을 커밋한 뒤 발송 실행기에 넘겨 기다리지 않는다.
	 * 가입 여부를 응답 내용과 응답 시간으로 드러내지 않도록 가입하지 않은 이메일, 카카오 회원, 1분 안의 재요청,
	 * 메일 발송 실패, 발송 대기열 거절 모두 예외 없이 끝난다 (MVP-A04, Issue #120).
	 * 새 링크 메일 발송에 성공해야 그 회원의 이전 링크가 무효가 된다. 보내지 못하면 이번 링크 기록만 지워 이전 링크는
	 * 원래 만료 시각까지 쓸 수 있고 바로 다시 요청할 수 있다.
	 */
	public void request(String rawEmail) {
		Email email = Email.of(rawEmail);
		String token = newToken();
		IssuedLink issued = transaction.execute(status -> issue(email, token));
		if (issued == null) {
			return;
		}
		try {
			mailExecutor.execute(() -> deliver(email, token, issued));
		} catch (RejectedExecutionException ex) {
			log.warn("재설정 메일 발송 대기열이 가득 차 이번 링크 기록을 지운다");
			discard(issued);
		}
	}

	/** 계정을 잠그고 1분 간격을 확인한 뒤 새 링크를 기록한다. 이전 링크는 여기서 지우지 않는다 */
	private IssuedLink issue(Email email, String token) {
		Long memberId = passwordResetMapper.findLocalAccountMemberIdForUpdate(email.value());
		if (memberId == null) {
			return null;
		}
		Instant now = clock.instant();
		Instant latest = passwordResetMapper.findLatestCreatedAt(memberId);
		if (latest != null && now.isBefore(latest.plus(RESEND_INTERVAL))) {
			return null;
		}
		IssuedLink issued = new IssuedLink(memberId, SecretHash.of(token), now);
		passwordResetMapper.insert(memberId, issued.tokenHash(), now.plus(TOKEN_TTL), now);
		return issued;
	}

	/** 발송 실행기에서 메일을 보내고 결과에 따라 이전 링크 또는 이번 링크를 지운다 */
	private void deliver(Email email, String token, IssuedLink issued) {
		try {
			PasswordResetToken stored = passwordResetMapper.findByTokenHash(issued.tokenHash());
			if (stored == null || !stored.isUsable(clock.instant())) {
				return;
			}
			mailSender.sendPasswordResetLink(email, properties.linkFor(token));
		} catch (MailDeliveryException ex) {
			// 발송부가 가린 받는 사람과 함께 실패를 로그로 남겼다
			discard(issued);
			return;
		} catch (RuntimeException ex) {
			// 예외 메시지에는 주소나 링크가 섞일 수 있어 클래스만 남긴다
			log.error("재설정 메일 발송 중 예기치 않은 오류로 이번 링크 기록을 지운다 cause={}", ex.getClass().getName());
			discard(issued);
			return;
		}
		try {
			transaction.executeWithoutResult(status -> {
				// 발급·재설정과 같이 계정 행을 먼저 잠근 뒤 링크를 정리한다.
				Long memberId = passwordResetMapper.findLocalAccountMemberIdForUpdate(email.value());
				if (memberId != null && memberId == issued.memberId()) {
					passwordResetMapper.deleteOthersCreatedBefore(memberId, issued.tokenHash(), issued.createdAt());
				}
			});
		} catch (RuntimeException ex) {
			log.error("재설정 메일은 보냈으나 이전 링크를 지우지 못했다 cause={}", ex.getClass().getName());
		}
	}

	/** 메일을 보내지 못한 이번 링크 기록만 지운다. 이전 링크와 이후 요청의 링크는 그대로 둔다 */
	private void discard(IssuedLink issued) {
		try {
			transaction.executeWithoutResult(status -> passwordResetMapper.deleteByTokenHash(issued.tokenHash()));
		} catch (RuntimeException ex) {
			log.error("보내지 못한 재설정 링크 기록을 지우지 못했다 cause={}", ex.getClass().getName());
		}
	}

	/** 기록한 재설정 링크. 증표 원문은 담지 않는다 */
	private record IssuedLink(long memberId, String tokenHash, Instant createdAt) {
	}

	/**
	 * 링크의 증표로 비밀번호를 바꾸고, 그 계정의 모든 로그인 묶음을 끝내고, 로그인 잠금을 푼다. 로그인시키지는 않는다.
	 * 비밀번호가 규칙에 맞지 않으면 아무것도 바꾸지 않아 같은 링크로 다시 시도할 수 있다.
	 *
	 * @throws BusinessException 증표가 없거나, 30분이 지났거나, 이미 썼거나, 새 요청으로 무효면
	 *     {@code AUTH_PASSWORD_RESET_EXPIRED}(이유를 구분하지 않는다). 비밀번호 규칙에 맞지 않으면 {@code INVALID_INPUT}
	 */
	@Transactional
	public void reset(String token, String newPassword) {
		String tokenHash = token == null || token.isBlank() ? null : SecretHash.of(token);
		// 소유자는 잠금 없이 찾고, 발급과 같은 계정→증표 순서로 잠근 뒤 현재 상태를 다시 읽는다.
		PasswordResetToken owner = tokenHash == null ? null : passwordResetMapper.findByTokenHash(tokenHash);
		PasswordResetToken stored = null;
		if (owner != null && passwordResetMapper.findLocalAccountMemberIdForUpdate(owner.email()) != null) {
			stored = passwordResetMapper.findByTokenHashForUpdate(tokenHash);
		}
		Instant now = clock.instant();
		if (stored == null || !stored.isUsable(now)) {
			throw new BusinessException(AuthErrorCode.AUTH_PASSWORD_RESET_EXPIRED, "재설정 링크가 만료됐거나 무효입니다.");
		}
		Email email = new Email(stored.email());
		if (!PasswordRule.isValid(newPassword, email)) {
			throw new BusinessException(CommonErrorCode.INVALID_INPUT, "비밀번호 규칙에 맞지 않습니다.");
		}
		passwordResetMapper.invalidateIssuedTokens(stored.memberId(), now);
		passwordResetMapper.updatePassword(stored.memberId(), passwordEncoder.encode(newPassword));
		loginService.unlock(email);
		loginTokenService.revokeAllFamilies(stored.memberId());
	}

	/**
	 * 하루 한 번 정리 (ERD 2. 인증 보조). 만료된 지 하루가 지난 링크를 지운다.
	 */
	@Transactional
	public void cleanUp() {
		passwordResetMapper.deleteExpiredBefore(clock.instant().minus(RETENTION));
	}

	private static String newToken() {
		byte[] bytes = new byte[TOKEN_BYTES];
		RANDOM.nextBytes(bytes);
		return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
	}
}
