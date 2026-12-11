package com.ssafy.etf.auth;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import org.springframework.core.task.TaskExecutor;
import org.springframework.core.task.TaskRejectedException;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

/**
 * 메일 발송 실행기를 대신한다. 기본은 호출한 스레드에서 바로 실행하고, 필요하면 별도 스레드나 거절로 바꾼다.
 */
class SwitchableTaskExecutor implements TaskExecutor {

	private final ThreadPoolTaskExecutor threads = new AuthMailConfig().authMailExecutor();
	private final List<Future<?>> submitted = new CopyOnWriteArrayList<>();
	private volatile boolean async;
	private volatile boolean rejectNext;

	SwitchableTaskExecutor() {
		threads.initialize();
	}

	@jakarta.annotation.PreDestroy
	void shutdown() {
		threads.shutdown();
	}

	@Override
	public void execute(Runnable task) {
		if (rejectNext) {
			rejectNext = false;
			throw new TaskRejectedException("테스트 대기열 가득 참");
		}
		if (async) {
			submitted.add(threads.submit(task));
		} else {
			task.run();
		}
	}

	/** 이후 작업을 별도 스레드에서 실행한다 */
	void runAsync() {
		async = true;
	}

	/** 이후 작업을 호출한 스레드에서 바로 실행한다 */
	void runSynchronously() {
		async = false;
		rejectNext = false;
	}

	/** 다음 작업 하나를 대기열이 가득 찬 것처럼 거절한다 */
	void rejectNext() {
		rejectNext = true;
	}

	int queuedTasks() {
		return threads.getThreadPoolExecutor().getQueue().size();
	}

	/** 별도 스레드에 넘긴 작업이 모두 끝날 때까지 기다린다 */
	void awaitSubmitted() throws Exception {
		for (Future<?> task : submitted) {
			task.get(10, TimeUnit.SECONDS);
		}
		submitted.clear();
	}
}
