package com.ssafy.etf.datacollect;

import java.time.LocalDate;

import org.springframework.stereotype.Service;

/**
 * 일상 수집 뒤 임베딩 작업까지 이어서 도는 실행 한 번 (data-pipeline.md 실행 방식과 일상 수집 5단계, Issue #268). 수동 갱신(ADMIN 배치 API)과
 * 자동 실행이 같이 쓰고, 공통 실행 잠금 안에서 부른다.
 * <ul>
 *   <li>목표 거래일의 공개({@code DAILY_PUBLISH})가 성공해 있고 그날이 지금 공개 기준일이면 {@code EMBEDDING}을 돈다. 이미 {@code SUCCESS}면
 *       다시 돌지 않는다. 더 늦은 공개가 있으면 지난 기준일로 실패 행을 덮어쓰지 않게 돌지 않는다.</li>
 *   <li>임베딩은 별도 작업으로 기록한다. 그 결과가 공개 성공을 바꾸지 않는다(성공 기준).</li>
 * </ul>
 */
@Service
public class DailyRunService {

	private final DailyCollectionService collectionService;
	private final EmbeddingJobService embeddingJobService;
	private final BatchRunLogMapper runLogMapper;
	private final DailyPublishMapper publishMapper;

	public DailyRunService(DailyCollectionService collectionService, EmbeddingJobService embeddingJobService,
		BatchRunLogMapper runLogMapper, DailyPublishMapper publishMapper) {
		this.collectionService = collectionService;
		this.embeddingJobService = embeddingJobService;
		this.runLogMapper = runLogMapper;
		this.publishMapper = publishMapper;
	}

	/**
	 * @param target 목표 거래일 T
	 */
	public void run(BatchRunContext context, LocalDate target) {
		collectionService.run(context, target);
		runEmbedding(context, target);
	}

	/** 공개가 끝난 목표 거래일의 임베딩만 다시 돈다. KRX·ETFro는 부르지 않는다. 임베딩을 도는 조건은 {@link #run}과 같다 */
	public void runEmbedding(BatchRunContext context, LocalDate target) {
		if (target.equals(publishMapper.findPublishedBaseDate()) && succeeded(BatchJob.DAILY_PUBLISH, target)
			&& !succeeded(BatchJob.EMBEDDING, target)) {
			embeddingJobService.run(context, target);
		}
	}

	private boolean succeeded(BatchJob job, LocalDate baseDate) {
		BatchRunLog runLog = runLogMapper.find(job, baseDate);
		return runLog != null && runLog.status() == BatchStatus.SUCCESS;
	}
}
