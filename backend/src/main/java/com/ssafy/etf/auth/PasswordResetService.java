package com.ssafy.etf.auth;

import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.interceptor.TransactionAspectSupport;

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

	public PasswordResetService(PasswordResetMapper passwordResetMapper, AuthMailSender mailSender,
		PasswordEncoder passwordEncoder, LoginTokenService loginTokenService, LoginService loginService,
		PasswordResetProperties properties, Clock clock) {
		this.passwordResetMapper = passwordResetMapper;
		this.mailSender = mailSender;
		this.passwordEncoder = passwordEncoder;
		this.loginTokenService = loginTokenService;
		this.loginService = loginService;
		this.properties = properties;
		this.clock = clock;
	}

	/**
	 * 이메일 계정이 있으면 재설정 링크를 메일로 보낸다. 새 링크 메일 발송에 성공하면 그 회원의 이전 링크는 무효가 된다.
	 * 가입 여부를 드러내지 않도록 가입하지 않은 이메일, 카카오 회원, 1분 안의 재요청, 메일 발송 실패 모두 예외 없이 끝난다.
	 * 메일을 보내지 못하면 새 링크 기록과 이전 링크 삭제를 롤백해 원래 만료 시각을 유지하고 바로 다시 요청할 수 있다.
	 */
	@Transactional
	public void request(String rawEmail) {
		Email email = Email.of(rawEmail);
		Long memberId = passwordResetMapper.findLocalAccountMemberIdForUpdate(email.value());
		if (memberId == null) {
			return;
		}
		Instant now = clock.instant();
		Instant latest = passwordResetMapper.findLatestCreatedAt(memberId);
		if (latest != null && now.isBefore(latest.plus(RESEND_INTERVAL))) {
			return;
		}
		String token = newToken();
		passwordResetMapper.deleteByMember(memberId);
		passwordResetMapper.insert(memberId, SecretHash.of(token), now.plus(TOKEN_TTL), now);
		try {
			mailSender.sendPasswordResetLink(email, properties.linkFor(token));
		} catch (MailDeliveryException ex) {
			// 응답은 그대로 두고 기록만 되돌린다. 발송부가 실패를 로그로 남겼다
			log.debug("재설정 메일 발송 실패로 링크 기록을 롤백한다");
			TransactionAspectSupport.currentTransactionStatus().setRollbackOnly();
		}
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
		passwordResetMapper.markUsed(stored.id(), now);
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
