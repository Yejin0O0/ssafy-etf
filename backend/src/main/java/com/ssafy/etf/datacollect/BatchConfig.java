package com.ssafy.etf.datacollect;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

/**
 * 배치 실행을 요청 처리와 떼어 돌리는 실행기 (data-pipeline.md 실행 방식과 일상 수집).
 */
@Configuration(proxyBeanMethods = false)
public class BatchConfig {

	/** 배치 실행기 빈 이름 */
	public static final String EXECUTOR = "batchExecutor";

	@Bean(EXECUTOR)
	ThreadPoolTaskExecutor batchExecutor() {
		ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
		// 공통 실행 잠금으로 한 번에 한 실행만 돈다
		executor.setCorePoolSize(1);
		executor.setMaxPoolSize(1);
		executor.setQueueCapacity(1);
		executor.setThreadNamePrefix("batch-");
		return executor;
	}

	/** 호출 간격·재시도 간격만큼 실제로 기다린다 */
	@Bean
	Sleeper sleeper() {
		return Sleeper.thread();
	}
}
