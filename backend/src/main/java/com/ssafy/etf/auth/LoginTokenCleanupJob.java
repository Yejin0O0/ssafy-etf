package com.ssafy.etf.auth;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * 하루 한 번 만료된 Refresh 토큰과 다 쓴 로그인 묶음(인증 설계 03), 오래된 로그인 실패 기록(ERD 1. 인증),
 * 만료된 이메일 인증 기록과 비밀번호 재설정 링크(ERD 2. 인증 보조)를 지운다. {@code etf.batch.enabled}가 false면 등록하지 않는다(BE 컨벤션 9절).
 */
@Component
@ConditionalOnProperty(name = "etf.batch.enabled", havingValue = "true", matchIfMissing = true)
public class LoginTokenCleanupJob {

	private final LoginTokenService loginTokenService;
	private final LoginService loginService;
	private final EmailVerificationService emailVerificationService;
	private final PasswordResetService passwordResetService;

	public LoginTokenCleanupJob(LoginTokenService loginTokenService, LoginService loginService,
		EmailVerificationService emailVerificationService, PasswordResetService passwordResetService) {
		this.loginTokenService = loginTokenService;
		this.loginService = loginService;
		this.emailVerificationService = emailVerificationService;
		this.passwordResetService = passwordResetService;
	}

	@Scheduled(cron = "0 0 4 * * *", zone = "Asia/Seoul")
	public void run() {
		loginTokenService.cleanUp();
	}

	/** 토큰 정리가 실패해도 따로 돌도록 다른 작업으로 둔다 */
	@Scheduled(cron = "0 10 4 * * *", zone = "Asia/Seoul")
	public void cleanUpLoginFailures() {
		loginService.cleanUp();
	}

	@Scheduled(cron = "0 20 4 * * *", zone = "Asia/Seoul")
	public void cleanUpEmailVerifications() {
		emailVerificationService.cleanUp();
	}

	@Scheduled(cron = "0 30 4 * * *", zone = "Asia/Seoul")
	public void cleanUpPasswordResetTokens() {
		passwordResetService.cleanUp();
	}
}
