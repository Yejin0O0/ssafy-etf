package com.ssafy.etf.recommendation;

import java.time.LocalDate;
import java.time.LocalDateTime;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.ssafy.etf.datacollect.BatchErrorType;

/**
 * 임베딩 작업({@code EMBEDDING})의 실패 행을 남긴다 (data-pipeline.md 수집 이력). 다른 기준일의 ①·② 행 삭제와 새 행 기록을 한 트랜잭션으로 한다.
 * 새 행 기록이 실패하면 삭제도 되돌려, 그 종목의 실패 행이 하나도 없는 상태가 남지 않는다(PR #263 리뷰, Issue #268).
 */
@Component
public class EtfEmbeddingFailureRecorder {

	private final EtfEmbeddingMapper mapper;

	public EtfEmbeddingFailureRecorder(EtfEmbeddingMapper mapper) {
		this.mapper = mapper;
	}

	/** 재시도 가능한 실패(①·②)를 남긴다. 종목마다 최신 기준일 하나만 둔다 */
	@Transactional
	public void recordRetryable(LocalDate baseDate, String ticker, BatchErrorType errorType, String errorMessage,
		LocalDateTime now) {
		mapper.deleteRetryableFailedItemsOnOtherDates(baseDate, ticker);
		mapper.upsertFailedItem(baseDate, ticker, errorType, errorMessage, now);
	}

	/** '생성 불가'를 ④로 남기고, 다시 시도할 일이 없어진 ①·② 행을 지운다 */
	@Transactional
	public void recordGenerationImpossible(LocalDate baseDate, String ticker, String errorMessage,
		LocalDateTime now) {
		mapper.deleteRetryableFailedItemsOnOtherDates(baseDate, ticker);
		mapper.upsertFailedItem(baseDate, ticker, BatchErrorType.VALIDATION, errorMessage, now);
	}
}
