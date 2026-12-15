package com.ssafy.etf.datacollect;

/**
 * 임베딩 작업 한 번의 종목 수 (data-pipeline.md 수집 이력).
 *
 * @param succeeded 임베딩을 만들었거나 다시 만들었거나 그대로 쓴 종목
 * @param retryableFailed 다음 {@code EMBEDDING}에서 다시 처리할 종목. API 호출 실패(①)와 상장 ETF의 입력 누락(②)
 * @param generationImpossible '생성 불가'(④)로 남긴 상장폐지 종목. 지금 폐지 기간에는 다시 처리하지 않는다
 */
public record EmbeddingOutcome(int succeeded, int retryableFailed, int generationImpossible) {
}
