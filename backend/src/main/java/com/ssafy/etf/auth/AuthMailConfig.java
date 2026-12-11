package com.ssafy.etf.auth;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

/**
 * 비밀번호 재설정 메일을 요청 처리와 떼어 보내는 실행기 (인증 설계 01 메일 발송, Issue #120).
 */
@Configuration(proxyBeanMethods = false)
public class AuthMailConfig {

	/** 재설정 메일 발송 실행기 빈 이름 */
	public static final String EXECUTOR = "authMailExecutor";

	@Bean(EXECUTOR)
	ThreadPoolTaskExecutor authMailExecutor() {
		ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
		// 발송과 결과 정리를 같은 순서로 끝낸 뒤 다음 메일을 보낸다.
		executor.setCorePoolSize(1);
		executor.setMaxPoolSize(1);
		executor.setQueueCapacity(100);
		executor.setThreadNamePrefix("auth-mail-");
		executor.setWaitForTasksToCompleteOnShutdown(true);
		executor.setAwaitTerminationSeconds(30);
		return executor;
	}
}
