package com.ssafy.etf.datacollect;

import java.time.LocalDate;

import org.springframework.stereotype.Service;

/**
 * 임베딩 작업({@code EMBEDDING}) 한 번 (data-pipeline.md 수집 이력·작업 상태와 복구, Issue #268). 공개와 따로 기록하고, 그 결과가 공개 성공을 바꾸지
 * 않는다.
 * <ul>
 *   <li>재시도 가능한 실패(①·②)가 남으면 {@code PARTIAL}이다. 다음 {@code EMBEDDING}이 그 종목만 다시 처리한다.</li>
 *   <li>'생성 불가'(④)는 다시 처리하지 않으므로 그것만 남으면 {@code SUCCESS}로 두고 건수를 사유에 남긴다. 실패 건수에는 넣는다.</li>
 *   <li>작업 자체를 진행할 수 없는 오류(DB 오류 등)는 던진다. 실행 잠금이 열린 시도를 {@code FAILED}로 남긴다.</li>
 * </ul>
 */
@Service
public class EmbeddingJobService {

	private final EmbeddingGenerator generator;

	public EmbeddingJobService(EmbeddingGenerator generator) {
		this.generator = generator;
	}

	/**
	 * @param target 목표 거래일 T. 이력과 실패 행의 기준일이다
	 */
	public BatchStatus run(BatchRunContext context, LocalDate target) {
		BatchAttempt attempt = context.start(BatchJob.EMBEDDING, target);
		EmbeddingOutcome outcome = generator.generate(target);
		BatchResult result = toResult(outcome);
		context.finish(attempt, result);
		return result.status();
	}

	private static BatchResult toResult(EmbeddingOutcome outcome) {
		int failCount = outcome.retryableFailed() + outcome.generationImpossible();
		int total = outcome.succeeded() + failCount;
		if (outcome.authFailure() != null) {
			// 키를 고치기 전에는 진행할 수 없다. 자동 실행은 다시 시작하지 않고 담당자가 수동 갱신한다(재시도 표 ③)
			return new BatchResult(BatchStatus.FAILED, total, outcome.succeeded(), failCount,
				BatchErrorType.AUTH_REQUEST,
				outcome.authFailure());
		}
		String message = failCount == 0 ? null
			: "재시도 대상 %d건, 생성 불가 %d건".formatted(outcome.retryableFailed(), outcome.generationImpossible());
		if (outcome.retryableFailed() > 0) {
			return new BatchResult(BatchStatus.PARTIAL, total, outcome.succeeded(), failCount,
				BatchErrorType.PARTIAL_FAILURE, message);
		}
		return new BatchResult(BatchStatus.SUCCESS, total, outcome.succeeded(), failCount, null, message);
	}
}
