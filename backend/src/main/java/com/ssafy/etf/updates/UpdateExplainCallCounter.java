package com.ssafy.etf.updates;

import java.time.Clock;
import java.time.LocalDate;

import org.springframework.stereotype.Component;

/**
 * 하루 해설 호출 한도를 센다 (data-pipeline.md '해설 ({@code UPDATE_EXPLAIN})'). 생성과 검사용 LLM 호출을 한국 날짜마다 함께 센다.
 * 테이블을 늘리지 않으려고 메모리에 센다. 서버를 다시 켜면 그날 센 수가 0부터 다시 시작한다.
 */
@Component
public class UpdateExplainCallCounter {

	private final Clock clock;
	private final int dailyLimit;
	private LocalDate day;
	private int used;

	public UpdateExplainCallCounter(Clock clock, UpdateExplainProperties properties) {
		this.clock = clock;
		this.dailyLimit = properties.dailyCallLimit();
	}

	/** 오늘 남은 호출이 {@code calls}번 이상인가 */
	public synchronized boolean hasRoom(int calls) {
		roll();
		return dailyLimit - used >= calls;
	}

	public synchronized void record() {
		roll();
		used++;
	}

	private void roll() {
		LocalDate today = clock.instant().atZone(UpdateWindow.KOREA).toLocalDate();
		if (!today.equals(day)) {
			day = today;
			used = 0;
		}
	}
}
