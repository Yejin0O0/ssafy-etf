package com.ssafy.etf.datacollect;

/**
 * 임베딩 작업 한 번의 종목 수 (data-pipeline.md 수집 이력).
 *
 * @param succeeded 임베딩을 만들었거나 다시 만들었거나 그대로 쓴 종목
 * @param retryableFailed 다음 {@code EMBEDDING}에서 다시 처리할 종목. API 호출 실패(①)와 상장 ETF의 입력 누락(②)
 * @param generationImpossible '생성 불가'(④)로 남긴 상장폐지 종목. 지금 폐지 기간에는 다시 처리하지 않는다
 * @param authFailure 임베딩 API 인증·요청 오류(③)로 남은 종목을 부르지 않고 멈췄으면 그 사유. 아니면 {@code null}
 */
public record EmbeddingOutcome(int succeeded, int retryableFailed, int generationImpossible, String authFailure) {

	/** 끝까지 처리한 결과 */
	public EmbeddingOutcome(int succeeded, int retryableFailed, int generationImpossible) {
		this(succeeded, retryableFailed, generationImpossible, null);
	}
}
