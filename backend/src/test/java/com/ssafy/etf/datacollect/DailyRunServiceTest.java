package com.ssafy.etf.datacollect;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.BDDMockito.*;
import static org.mockito.Mockito.*;

import java.time.LocalDate;
import java.time.LocalDateTime;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.InOrder;

/**
 * 일상 수집 뒤 임베딩 작업까지 이어서 도는 실행 한 번 (data-pipeline.md 실행 방식과 일상 수집 5단계·성공 기준, Issue #268). 기준일(2097년)은 가짜
 * 값이다.
 */
class DailyRunServiceTest {

	private static final LocalDate TARGET = LocalDate.of(2097, 3, 6);

	private final DailyCollectionService collectionService = mock(DailyCollectionService.class);
	private final EmbeddingJobService embeddingJobService = mock(EmbeddingJobService.class);
	private final BatchRunLogMapper runLogMapper = mock(BatchRunLogMapper.class);
	private final DailyPublishMapper publishMapper = mock(DailyPublishMapper.class);
	private final BatchRunContext context = new BatchRunContext(mock(BatchRunLogService.class));
	private final DailyRunService service = new DailyRunService(collectionService, embeddingJobService,
		runLogMapper, publishMapper);

	@BeforeEach
	void setUp() {
		given(publishMapper.findPublishedBaseDate()).willReturn(TARGET);
	}

	@Test
	@DisplayName("일상 수집으로 목표 거래일이 공개되면 이어서 임베딩 작업을 돈다")
	void runsEmbeddingAfterPublish() {
		willAnswer(invocation -> {
			log(BatchJob.DAILY_PUBLISH, BatchStatus.SUCCESS);
			return null;
		}).given(collectionService).run(context, TARGET);

		service.run(context, TARGET);

		InOrder order = inOrder(collectionService, embeddingJobService);
		order.verify(collectionService).run(context, TARGET);
		order.verify(embeddingJobService).run(context, TARGET);
	}

	@Test
	@DisplayName("공개되지 않았으면 임베딩 작업을 돌지 않는다")
	void skipsEmbeddingWithoutPublish() {
		log(BatchJob.DAILY_PUBLISH, BatchStatus.FAILED);

		service.run(context, TARGET);

		verify(collectionService).run(context, TARGET);
		verifyNoInteractions(embeddingJobService);
	}

	@Test
	@DisplayName("이미 공개됐고 임베딩도 성공했으면 임베딩을 다시 돌지 않는다")
	void skipsSucceededEmbedding() {
		log(BatchJob.DAILY_PUBLISH, BatchStatus.SUCCESS);
		log(BatchJob.EMBEDDING, BatchStatus.SUCCESS);

		service.run(context, TARGET);

		verifyNoInteractions(embeddingJobService);
	}

	@Test
	@DisplayName("이미 공개됐고 임베딩이 PARTIAL이면 수동 갱신에서도 임베딩을 다시 돈다")
	void rerunsPartialEmbedding() {
		log(BatchJob.DAILY_PUBLISH, BatchStatus.SUCCESS);
		log(BatchJob.EMBEDDING, BatchStatus.PARTIAL);

		service.run(context, TARGET);

		verify(embeddingJobService).run(context, TARGET);
	}

	@Test
	@DisplayName("더 늦은 기준일이 공개돼 있으면 지난 목표 거래일의 임베딩을 돌지 않는다")
	void skipsEmbeddingOfOlderTarget() {
		given(publishMapper.findPublishedBaseDate()).willReturn(TARGET.plusDays(3));
		log(BatchJob.DAILY_PUBLISH, BatchStatus.SUCCESS);

		service.run(context, TARGET);

		verifyNoInteractions(embeddingJobService);
	}

	@Test
	@DisplayName("임베딩만 다시 돌 때는 일상 수집(KRX·ETFro)을 부르지 않는다")
	void embeddingOnlyDoesNotCollect() {
		given(publishMapper.findPublishedBaseDate()).willReturn(TARGET);
		log(BatchJob.DAILY_PUBLISH, BatchStatus.SUCCESS);

		service.runEmbedding(context, TARGET);

		verify(embeddingJobService).run(context, TARGET);
		verifyNoInteractions(collectionService);
	}

	@Test
	@DisplayName("임베딩만 다시 돌 때도 더 늦은 기준일이 공개돼 있으면 지난 목표 거래일의 임베딩을 돌지 않는다")
	void embeddingOnlySkipsOlderTarget() {
		given(publishMapper.findPublishedBaseDate()).willReturn(TARGET.plusDays(3));
		log(BatchJob.DAILY_PUBLISH, BatchStatus.SUCCESS);

		service.runEmbedding(context, TARGET);

		verifyNoInteractions(embeddingJobService);
	}

	private void log(BatchJob job, BatchStatus status) {
		LocalDateTime now = LocalDateTime.of(2097, 3, 9, 0, 0);
		given(runLogMapper.find(job, TARGET)).willReturn(
			new BatchRunLog(job, TARGET, status, null, null, null, null, null, 0, now, now, now));
	}
}
