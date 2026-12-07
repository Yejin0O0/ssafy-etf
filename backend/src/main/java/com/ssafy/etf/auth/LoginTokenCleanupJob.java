package com.ssafy.etf.auth;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * 하루 한 번 만료된 Refresh 토큰과 다 쓴 로그인 묶음을 지운다 (인증 설계 03).
 */
@Component
public class LoginTokenCleanupJob {

	private final LoginTokenService loginTokenService;

	public LoginTokenCleanupJob(LoginTokenService loginTokenService) {
		this.loginTokenService = loginTokenService;
	}

	@Scheduled(cron = "0 0 4 * * *", zone = "Asia/Seoul")
	public void run() {
		loginTokenService.cleanUp();
	}
}
