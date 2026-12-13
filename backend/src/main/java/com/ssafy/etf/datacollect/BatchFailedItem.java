package com.ssafy.etf.datacollect;

/**
 * {@code batch_failed_item}의 실패 종목 하나 (data-pipeline.md 수집 이력).
 */
public record BatchFailedItem(String ticker, BatchErrorType errorType, String errorMessage) {
}
