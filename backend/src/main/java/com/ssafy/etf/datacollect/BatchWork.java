package com.ssafy.etf.datacollect;

/**
 * 공통 실행 잠금을 가진 채 도는 배치 작업. 수집 이력은 받은 {@link BatchRunContext}로 남긴다.
 */
@FunctionalInterface
public interface BatchWork {

	void run(BatchRunContext context);
}
