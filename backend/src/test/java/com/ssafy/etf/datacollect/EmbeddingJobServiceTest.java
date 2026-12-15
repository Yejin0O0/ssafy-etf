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
import org.mockito.ArgumentCaptor;

/**
 * 임베딩 작업({@code EMBEDDING}) 한 번의 이력 (data-pipeline.md 수집 이력·작업 상태와 복구, Issue #268). 임베딩 생성은 대역으로 바꾼다. 기준일(2097년)은
 * 가짜 값이다.
 */
class EmbeddingJobServiceTest {

	private static final LocalDate TARGET = LocalDate.of(2097, 3, 6);
	private static final BatchAttempt ATTEMPT = new BatchAttempt(BatchJob.EMBEDDING, TARGET,
		LocalDateTime.of(2097, 3, 9, 0, 0));

	private final EmbeddingGenerator generator = mock(EmbeddingGenerator.class);
	private final BatchRunLogService logService = mock(BatchRunLogService.class);
	private final BatchRunContext context = new BatchRunContext(logService);
	private final EmbeddingJobService service = new EmbeddingJobService(generator);

	@BeforeEach
	void setUp() {
		given(logService.start(BatchJob.EMBEDDING, TARGET)).willReturn(ATTEMPT);
	}

	@Test
	@DisplayName("재시도 가능한 실패(①·②)가 남으면 EMBEDDING은 PARTIAL이고 실패 건수를 남긴다")
	void partialWhenRetryableFailuresRemain() {
		given(generator.generate(TARGET)).willReturn(new EmbeddingOutcome(7, 2, 1));

		assertThat(service.run(context, TARGET)).isEqualTo(BatchStatus.PARTIAL);

		BatchResult result = finished();
		assertThat(result.status()).isEqualTo(BatchStatus.PARTIAL);
		assertThat(result.errorType()).isEqualTo(BatchErrorType.PARTIAL_FAILURE);
		assertThat(result.totalCount()).isEqualTo(10);
		assertThat(result.successCount()).isEqualTo(7);
		assertThat(result.failCount()).isEqualTo(3);
		assertThat(result.errorMessage()).isEqualTo("재시도 대상 2건, 생성 불가 1건");
	}

	@Test
	@DisplayName("'생성 불가'(④)만 남으면 다시 처리할 종목이 없어 SUCCESS이고 그 건수를 사유에 남긴다")
	void successWhenOnlyGenerationImpossibleRemains() {
		given(generator.generate(TARGET)).willReturn(new EmbeddingOutcome(5, 0, 2));

		assertThat(service.run(context, TARGET)).isEqualTo(BatchStatus.SUCCESS);

		BatchResult result = finished();
		assertThat(result.errorType()).isNull();
		assertThat(result.failCount()).isEqualTo(2);
		assertThat(result.errorMessage()).contains("생성 불가 2");
	}

	@Test
	@DisplayName("임베딩 API 인증·요청 오류(③)로 멈췄으면 EMBEDDING은 FAILED이고 ③으로 남긴다")
	void failedWhenAuthFailureStopsGeneration() {
		given(generator.generate(TARGET)).willReturn(new EmbeddingOutcome(3, 0, 0, "임베딩 API 오류 응답 status=401"));

		assertThat(service.run(context, TARGET)).isEqualTo(BatchStatus.FAILED);

		BatchResult result = finished();
		assertThat(result.errorType()).isEqualTo(BatchErrorType.AUTH_REQUEST);
		assertThat(result.successCount()).isEqualTo(3);
		assertThat(result.errorMessage()).contains("status=401");
	}

	@Test
	@DisplayName("실패가 없으면 SUCCESS이고 사유를 비운다")
	void successWithoutFailures() {
		given(generator.generate(TARGET)).willReturn(new EmbeddingOutcome(5, 0, 0));

		assertThat(service.run(context, TARGET)).isEqualTo(BatchStatus.SUCCESS);

		BatchResult result = finished();
		assertThat(result.failCount()).isZero();
		assertThat(result.errorMessage()).isNull();
	}

	@Test
	@DisplayName("임베딩 생성이 예외로 끝나면 이력을 끝내지 않고 던진다(실행 잠금이 FAILED로 남긴다)")
	void propagatesGenerationException() {
		given(generator.generate(TARGET)).willThrow(new IllegalStateException("DB 오류"));

		assertThatThrownBy(() -> service.run(context, TARGET)).isInstanceOf(IllegalStateException.class);

		verify(logService).start(BatchJob.EMBEDDING, TARGET);
		verify(logService, never()).finish(any(), any());
	}

	private BatchResult finished() {
		ArgumentCaptor<BatchResult> captor = ArgumentCaptor.forClass(BatchResult.class);
		verify(logService).finish(eq(ATTEMPT), captor.capture());
		return captor.getValue();
	}
}
