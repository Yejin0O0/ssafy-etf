package com.ssafy.etf.datacollect;

/**
 * 배치 작업 하나가 끝났을 때 수집 이력에 남기는 결과. 세지 못한 건수는 {@code null}이다.
 *
 * @param errorType 재시도 표의 ①~⑤. 표에 없는 작업 예외는 {@code null}
 * @param unidentifiedCount KRX 수집이 종목코드를 알 수 없어 제외한 행 수. 다른 작업과 세지 못한 경우는 {@code null}
 */
public record BatchResult(BatchStatus status, Integer totalCount, Integer successCount, Integer failCount,
	BatchErrorType errorType, String errorMessage, Integer unidentifiedCount) {

	/** 식별 불가 행 수를 세지 않는 작업의 결과 */
	public BatchResult(BatchStatus status, Integer totalCount, Integer successCount, Integer failCount,
		BatchErrorType errorType, String errorMessage) {
		this(status, totalCount, successCount, failCount, errorType, errorMessage, null);
	}

	public static BatchResult success(int totalCount, int successCount, int failCount) {
		return new BatchResult(BatchStatus.SUCCESS, totalCount, successCount, failCount, null, null);
	}

	public static BatchResult failed(BatchErrorType errorType, String errorMessage) {
		return new BatchResult(BatchStatus.FAILED, null, null, null, errorType, errorMessage);
	}
}
