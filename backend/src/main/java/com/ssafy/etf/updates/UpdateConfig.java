package com.ssafy.etf.updates;

import java.time.Clock;
import java.util.concurrent.Executor;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.TaskScheduler;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

import com.ssafy.etf.datacollect.BatchRunLogService;
import com.ssafy.etf.datacollect.BatchRunner;
import com.ssafy.etf.datacollect.Sleeper;

/**
 * ETF 소식 배치 설정 (data-pipeline.md 'ETF 소식 수집').
 * <ul>
 *   <li>소식 작업은 ETF 데이터 작업과 다른 실행 잠금과 실행기를 쓴다. 쓰는 테이블이 겹치지 않고, 일상 수집의 재시도가
 *   소식 수집을 막지 않게 하기 위해서다. 소식 작업끼리는 한 번에 하나씩 돈다.</li>
 *   <li>출처마다 호출 간격과 재시도를 따로 둔다.</li>
 * </ul>
 */
@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(UpdateProperties.class)
public class UpdateConfig {

	public static final String RUNNER = "updateBatchRunner";
	public static final String EXECUTOR = "updateBatchExecutor";
	public static final String DART_CALLER = "dartCaller";
	public static final String SEC_CALLER = "secCaller";

	@Bean(EXECUTOR)
	ThreadPoolTaskExecutor updateBatchExecutor() {
		ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
		executor.setCorePoolSize(1);
		executor.setMaxPoolSize(1);
		executor.setQueueCapacity(1);
		executor.setThreadNamePrefix("update-batch-");
		return executor;
	}

	@Bean(RUNNER)
	BatchRunner updateBatchRunner(
		@Qualifier(EXECUTOR)
		Executor executor, TaskScheduler scheduler, BatchRunLogService logService, Clock clock) {
		return new BatchRunner(executor, scheduler, logService, clock);
	}

	@Bean(DART_CALLER)
	UpdateCaller dartCaller(UpdateProperties properties, Sleeper sleeper) {
		return new UpdateCaller("DART", properties.dart().callInterval(), properties.retryBackoff(), sleeper);
	}

	@Bean(SEC_CALLER)
	UpdateCaller secCaller(UpdateProperties properties, Sleeper sleeper) {
		return new UpdateCaller("SEC", properties.sec().callInterval(), properties.retryBackoff(), sleeper);
	}
}
