package com.ssafy.etf.datacollect;

import static org.mockito.ArgumentMatchers.*;
import static org.mockito.BDDMockito.*;

import java.time.LocalDate;
import java.time.LocalDateTime;

import org.mockito.InOrder;

/**
 * 다른 패키지의 테스트가 가짜 {@link BatchRunLogService}를 쓰게 돕는다. 이력 서비스의 메서드는 패키지 안에서만 보인다.
 */
public final class BatchRunLogStubs {

	private BatchRunLogStubs() {
		// 인스턴스를 만들지 않는다
	}

	/** 이력 시작이 요청한 작업·기준일의 시도를 돌려주게 한다 */
	public static void stubStart(BatchRunLogService logService, LocalDateTime startedAt) {
		given(logService.start(any(), any())).willAnswer(invocation -> new BatchAttempt(invocation.getArgument(0),
			invocation.getArgument(1), startedAt));
	}

	public static void verifyStarted(InOrder order, BatchRunLogService logService, BatchJob job, LocalDate baseDate) {
		order.verify(logService, timeout(5000)).start(job, baseDate);
	}
}
