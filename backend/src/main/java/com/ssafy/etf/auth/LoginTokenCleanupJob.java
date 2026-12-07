package com.ssafy.etf.auth;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * 하루 한 번 만료된 Refresh 토큰과 다 쓴 로그인 묶음(인증 설계 03), 오래된 로그인 실패 기록(ERD 1. 인증)을 지운다.
 */
@Component
public class LoginTokenCleanupJob {

	private final LoginTokenService loginTokenService;
	private final LoginService loginService;

	public LoginTokenCleanupJob(LoginTokenService loginTokenService, LoginService loginService) {
		this.loginTokenService = loginTokenService;
		this.loginService = loginService;
	}

	@Scheduled(cron = "0 0 4 * * *", zone = "Asia/Seoul")
	public void run() {
		loginTokenService.cleanUp();
		loginService.cleanUp();
	}
}
