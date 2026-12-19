package com.ssafy.etf.updates;

import java.time.Clock;
import java.time.LocalDate;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.ssafy.etf.datacollect.BatchResult;

/**
 * 보관 정리 ({@code UPDATE_CLEANUP}, UPD-07). 발표일에서 90일이 된 날(발표일 ≤ 오늘 − 90일, 한국 날짜)부터 원문 발췌와 해설을 지운다.
 * 소식 원본(제목·발표일·원문 링크)은 남긴다.
 */
@Service
public class UpdateCleanupService {

	static final int RETENTION_DAYS = 90;

	private static final Logger log = LoggerFactory.getLogger(UpdateCleanupService.class);

	private final UpdateExplanationMapper mapper;
	private final Clock clock;

	public UpdateCleanupService(UpdateExplanationMapper mapper, Clock clock) {
		this.mapper = mapper;
		this.clock = clock;
	}

	@Transactional
	public BatchResult cleanup() {
		LocalDate lastExpired = clock.instant().atZone(UpdateWindow.KOREA).toLocalDate().minusDays(RETENTION_DAYS);
		int texts = mapper.deleteSourceTextsPublishedOnOrBefore(lastExpired);
		int explanations = mapper.deleteExplanationsPublishedOnOrBefore(lastExpired);
		log.info("보관 기간이 지난 원문 발췌와 해설을 지웠다: sourceTexts={}, explanations={}", texts, explanations);
		return BatchResult.success(texts + explanations, texts + explanations, 0);
	}
}
