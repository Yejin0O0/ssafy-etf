package com.ssafy.etf.recommendation;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.dao.DataAccessResourceFailureException;

import com.ssafy.etf.datacollect.BatchErrorType;
import com.ssafy.etf.datacollect.EmbeddingOutcome;

/** ETF 임베딩 생성 배치 (MVP-L09, ADR 0024). 임베딩 API와 Mapper는 대역으로 바꾼다. */
class EtfEmbeddingServiceTest {
	private static final String MODEL = "text-embedding-3-small";
	private static final LocalDate BASE_DATE = LocalDate.of(2026, 12, 8);
	private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 8, 13, 0);
	private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-12-08T04:00:00Z"), ZoneId.of("Asia/Seoul"));

	private EtfEmbeddingMapper mapper;
	private EtfEmbeddingIndex index;
	private EtfEmbeddingFailureRecorder failureRecorder;
	private FakeEmbeddingClient client;
	private EtfEmbeddingService service;

	@BeforeEach
	void setUp() {
		mapper = mock(EtfEmbeddingMapper.class);
		client = new FakeEmbeddingClient();
		index = mock(EtfEmbeddingIndex.class);
		failureRecorder = mock(EtfEmbeddingFailureRecorder.class);
		service = new EtfEmbeddingService(mapper, client, CLOCK, index, failureRecorder);
	}

	@Test
	@DisplayName("임베딩이 없는 ETF는 기초지수명과 구성종목명 텍스트로 임베딩을 만들어 저장한다")
	void createsEmbeddingForEtfWithoutOne() {
		givenSources(source("D00001", "더미 반도체 지수", null, "더미전자"), source("D00001", "더미 반도체 지수", null, "더미화학"));

		EtfEmbeddingBatchResult result = service.generateAll(BASE_DATE);

		EtfEmbeddingRow saved = savedRows().getFirst();
		assertThat(saved.ticker()).isEqualTo("D00001");
		assertThat(saved.inputText()).isEqualTo("더미 반도체 지수\n더미전자\n더미화학");
		assertThat(saved.textHash()).isEqualTo(EtfEmbeddingText.hash("더미 반도체 지수\n더미전자\n더미화학"));
		assertThat(saved.model()).isEqualTo(MODEL);
		assertThat(EtfEmbeddingVector.fromBytes(saved.vector())).containsExactly(1f, 2f);
		assertThat(saved.createdAt()).isEqualTo(LocalDateTime.of(2026, 12, 8, 13, 0));
		assertThat(result.created()).isEqualTo(1);
	}

	@Test
	@DisplayName("임베딩 생성이 끝나면 메모리의 임베딩을 다시 읽어 다음 추천 갱신부터 반영한다")
	void reloadsIndexAfterGeneration() {
		givenSources(source("D00001", "더미 반도체 지수", null, "더미전자"));

		service.generateAll(BASE_DATE);

		var order = inOrder(mapper, index);
		order.verify(mapper).upsert(any());
		order.verify(index).reloadOrThrow();
	}

	@Test
	@DisplayName("벡터를 저장한 뒤 메모리로 다시 읽지 못하면 작업을 실패로 넘겨 다음 실행이 다시 읽게 한다")
	void propagatesIndexReloadFailure() {
		givenSources(source("D00001", "더미 반도체 지수", null, "더미전자"));
		doThrow(new DataAccessResourceFailureException("DB 연결 실패")).when(index).reloadOrThrow();

		assertThatThrownBy(() -> service.generate(BASE_DATE)).isInstanceOf(DataAccessResourceFailureException.class);

		verify(mapper).upsert(any());
	}

	@Test
	@DisplayName("KRX 기초지수명이 없으면 ETFro 기초지수명을 쓰고, 둘 다 없으면 구성종목명만으로 만든다")
	void fallsBackToEtfroIndexNameThenHoldingsOnly() {
		givenSources(source("D00001", null, "더미 ETFro 지수", "더미전자"), source("D00002", null, null, "더미화학"));

		service.generateAll(BASE_DATE);

		assertThat(savedRows()).extracting(EtfEmbeddingRow::inputText)
			.containsExactly("더미 ETFro 지수\n더미전자", "더미화학");
	}

	@Test
	@DisplayName("구성종목명이 없는 ETF는 API를 부르지 않고 저장하지 않으며, 입력 누락(임베딩 없음)으로 나온다")
	void reportsEtfWithoutTextAsMissingInput() {
		givenSources(source("D00001", "더미 지수", null, null), source("D00002", "더미 지수2", null, "더미전자"));

		EtfEmbeddingBatchResult result = service.generateAll(BASE_DATE);

		assertThat(result.missingInput()).containsExactly("D00001");
		assertThat(client.texts).containsExactly("더미 지수2\n더미전자");
		assertThat(savedRows()).extracting(EtfEmbeddingRow::ticker).containsExactly("D00002");
	}

	@Test
	@DisplayName("입력 텍스트가 바뀐 ETF는 임베딩을 다시 만들어 덮어쓴다")
	void regeneratesWhenTextChanged() {
		givenSources(source("D00001", "더미 지수", null, "더미전자"));
		givenStates(new EtfEmbeddingState("D00001", EtfEmbeddingText.hash("더미 지수\n옛종목"), MODEL));

		EtfEmbeddingBatchResult result = service.generateAll(BASE_DATE);

		assertThat(savedRows()).extracting(EtfEmbeddingRow::inputText).containsExactly("더미 지수\n더미전자");
		assertThat(result.updated()).isEqualTo(1);
	}

	@Test
	@DisplayName("입력 텍스트가 같은 ETF는 API를 부르지 않고 기존 임베딩을 재사용한다")
	void reusesWhenTextUnchanged() {
		givenSources(source("D00001", "더미 지수", null, "더미전자"));
		givenStates(new EtfEmbeddingState("D00001", EtfEmbeddingText.hash("더미 지수\n더미전자"), MODEL));

		EtfEmbeddingBatchResult result = service.generateAll(BASE_DATE);

		assertThat(client.texts).isEmpty();
		verify(mapper, never()).upsert(any());
		assertThat(result.reused()).isEqualTo(1);
	}

	@Test
	@DisplayName("텍스트가 같아도 다른 모델로 만든 임베딩은 지금 모델로 다시 만든다")
	void regeneratesWhenModelDiffers() {
		givenSources(source("D00001", "더미 지수", null, "더미전자"));
		givenStates(new EtfEmbeddingState("D00001", EtfEmbeddingText.hash("더미 지수\n더미전자"), "old-model"));

		EtfEmbeddingBatchResult result = service.generateAll(BASE_DATE);

		assertThat(savedRows()).extracting(EtfEmbeddingRow::model).containsExactly(MODEL);
		assertThat(result.updated()).isEqualTo(1);
	}

	@Test
	@DisplayName("임베딩 API가 한 ETF에서 실패해도 배치는 멈추지 않고 나머지를 저장하며, 실패 종목을 결과에 남긴다")
	void continuesBatchWhenApiFails() {
		givenSources(source("D00001", "더미 지수1", null, "더미전자"), source("D00002", "더미 지수2", null, "더미화학"),
			source("D00003", "더미 지수3", null, "더미바이오"));
		client.failOn.add("더미 지수2\n더미화학");

		EtfEmbeddingBatchResult result = service.generateAll(BASE_DATE);

		assertThat(result.failed()).containsExactly("D00002");
		assertThat(savedRows()).extracting(EtfEmbeddingRow::ticker).containsExactly("D00001", "D00003");
		assertThat(result.created()).isEqualTo(2);
	}

	@Test
	@DisplayName("임베딩 API가 인증·요청 오류(③)면 남은 ETF를 부르지 않고 멈추며, 종목 실패로 남기지 않는다")
	void stopsBatchOnAuthFailure() {
		givenSources(source("D00001", "더미 지수1", null, "더미전자"), source("D00002", "더미 지수2", null, "더미화학"));
		client.unauthorized = true;

		EmbeddingOutcome outcome = service.generate(BASE_DATE);

		assertThat(outcome.authFailure()).contains("status=401");
		assertThat(client.texts).hasSize(1);
		verifyNoInteractions(failureRecorder);
		verify(mapper, never()).upsert(any());
	}

	@Test
	@DisplayName("③으로 멈춘 뒤 메모리로 다시 읽기가 실패해도 ③ 분류를 남긴다")
	void keepsAuthFailureWhenReloadFails() {
		givenSources(source("D00001", "더미 지수1", null, "더미전자"));
		client.unauthorized = true;

		EmbeddingOutcome outcome = service.generate(BASE_DATE);

		assertThat(outcome.authFailure()).isNotNull();
		verify(index).reload();
		verify(index, never()).reloadOrThrow();
	}

	@Test
	@DisplayName("재생성에 실패하면 기존 임베딩을 덮어쓰지 않고, 다음 배치에서 다시 시도한다")
	void keepsOldEmbeddingAndRetriesNextBatchWhenRegenerationFails() {
		givenSources(source("D00001", "더미 지수", null, "더미전자"));
		givenStates(new EtfEmbeddingState("D00001", EtfEmbeddingText.hash("더미 지수\n옛종목"), MODEL));
		client.failOn.add("더미 지수\n더미전자");

		EtfEmbeddingBatchResult first = service.generateAll(BASE_DATE);

		assertThat(first.failed()).containsExactly("D00001");
		verify(mapper, never()).upsert(any());

		client.failOn.clear();
		EtfEmbeddingBatchResult next = service.generateAll(BASE_DATE);

		assertThat(next.failed()).isEmpty();
		assertThat(next.updated()).isEqualTo(1);
		assertThat(client.texts).containsExactly("더미 지수\n더미전자", "더미 지수\n더미전자");
	}

	@Test
	@DisplayName("시작할 때 이전 임베딩이 있는 상장폐지 ETF의 재시도 가능한 실패 행을 지운다")
	void clearsRetryableRowsOfDelistedEtfWithEmbeddingFirst() {
		givenSources();

		service.generateAll(BASE_DATE);

		verify(mapper).deleteRetryableFailedItemsOfDelistedWithEmbedding();
	}

	@Test
	@DisplayName("상장 ETF가 입력 누락이면 API를 부르지 않고 입력 누락(NOT_REFLECTED)을 기록하며 이전 임베딩은 그대로 둔다")
	void listedMissingInputRecordsNotReflected() {
		givenSources(source("T00001", "테스트 지수", null, null));
		givenStates(new EtfEmbeddingState("T00001", EtfEmbeddingText.hash("테스트 지수\n테스트 종목 A"), MODEL));

		EtfEmbeddingBatchResult result = service.generateAll(BASE_DATE);

		assertThat(client.texts).isEmpty();
		verify(mapper, never()).upsert(any());
		verify(failureRecorder).recordRetryable(eq(BASE_DATE), eq("T00001"), eq(BatchErrorType.NOT_REFLECTED),
			contains("입력 누락"), eq(NOW));
		assertThat(result.missingInput()).containsExactly("T00001");
	}

	@Test
	@DisplayName("임베딩을 만들면 그 종목의 EMBEDDING 실패 행을 모두 지운다")
	void createdClearsAllEmbeddingFailedItems() {
		givenSources(source("T00001", "테스트 지수", null, "테스트 종목 A"));

		service.generateAll(BASE_DATE);

		var order = inOrder(mapper);
		order.verify(mapper).upsert(any());
		order.verify(mapper).deleteFailedItems("T00001");
	}

	@Test
	@DisplayName("기존 임베딩을 재사용하면 그 종목의 재시도 가능한 실패 행만 지운다")
	void reusedClearsRetryableFailedItems() {
		givenSources(source("T00001", "테스트 지수", null, "테스트 종목 A"));
		givenStates(new EtfEmbeddingState("T00001", EtfEmbeddingText.hash("테스트 지수\n테스트 종목 A"), MODEL));

		service.generateAll(BASE_DATE);

		verify(mapper).deleteRetryableFailedItems("T00001");
		verify(mapper, never()).deleteFailedItems(any());
	}

	@Test
	@DisplayName("임베딩이 없는 상장폐지 ETF는 마지막 스냅샷의 이름과 기초지수명으로 임베딩을 만든다")
	void createsEmbeddingForDelistedEtfFromSnapshot() {
		givenSources(delistedSource("T00001", "테스트 지수", "테스트 ETFro 지수", "테스트 종목 A"),
			delistedSource("T00001", "테스트 지수", "테스트 ETFro 지수", "테스트 종목 B"));

		EtfEmbeddingBatchResult result = service.generateAll(BASE_DATE);

		assertThat(savedRows()).extracting(EtfEmbeddingRow::inputText).containsExactly("테스트 지수\n테스트 종목 A\n테스트 종목 B");
		verify(mapper).deleteFailedItems("T00001");
		assertThat(result.created()).isEqualTo(1);
	}

	@Test
	@DisplayName("상장폐지 ETF도 KRX 기초지수명이 비어 있으면 ETFro 기초지수명을 쓴다")
	void delistedUsesEtfroIndexNameWhenKrxBlank() {
		givenSources(delistedSource("T00001", " ", "테스트 ETFro 지수", "테스트 종목 A"));

		service.generateAll(BASE_DATE);

		assertThat(savedRows()).extracting(EtfEmbeddingRow::inputText).containsExactly("테스트 ETFro 지수\n테스트 종목 A");
	}

	@Test
	@DisplayName("임베딩이 없는 상장폐지 ETF가 스냅샷에 쓸 이름이 없으면 API를 부르지 않고 생성 불가(VALIDATION)로 기록하며, 결과에 실패와 따로 나온다")
	void delistedWithoutNamesRecordsGenerationImpossible() {
		givenSources(delistedSource("T00001", "테스트 지수", null, null), source("T00002", "테스트 지수2", null, null));

		EtfEmbeddingBatchResult result = service.generateAll(BASE_DATE);

		assertThat(client.texts).isEmpty();
		verify(failureRecorder).recordGenerationImpossible(eq(BASE_DATE), eq("T00001"), contains("생성 불가"), eq(NOW));
		verify(failureRecorder, never()).recordRetryable(any(), eq("T00001"), any(), any(), any());
		assertThat(result.generationImpossible()).containsExactly("T00001");
		assertThat(result.missingInput()).containsExactly("T00002");
		assertThat(result.failed()).isEmpty();
	}

	@Test
	@DisplayName("임베딩 API 호출이 실패하면 상장·상장폐지 모두 일시적 호출 실패(TRANSIENT_CALL)를 기록하고 실패 행을 지우지 않는다")
	void apiFailureRecordsTransientCallForListedAndDelisted() {
		givenSources(source("T00001", "테스트 지수1", null, "테스트 종목 A"),
			delistedSource("T00002", "테스트 지수2", null, "테스트 종목 B"));
		client.failOn.add("테스트 지수1\n테스트 종목 A");
		client.failOn.add("테스트 지수2\n테스트 종목 B");

		EtfEmbeddingBatchResult result = service.generateAll(BASE_DATE);

		for (String ticker : List.of("T00001", "T00002")) {
			verify(failureRecorder).recordRetryable(eq(BASE_DATE), eq(ticker), eq(BatchErrorType.TRANSIENT_CALL),
				contains("status=500"), eq(NOW));
		}
		verify(mapper, never()).deleteFailedItems(any());
		assertThat(result.failed()).containsExactly("T00001", "T00002");
	}

	@Test
	@DisplayName("API 실패 사유가 1000자를 넘으면 잘라서 기록한다")
	void truncatesLongFailureMessage() {
		givenSources(source("T00001", "테스트 지수", null, "테스트 종목 A"));
		client.failOn.add("테스트 지수\n테스트 종목 A");
		client.failureMessage = "가".repeat(1200);

		service.generateAll(BASE_DATE);

		verify(failureRecorder).recordRetryable(eq(BASE_DATE), eq("T00001"), eq(BatchErrorType.TRANSIENT_CALL),
			eq("가".repeat(1000)), eq(NOW));
	}

	@Test
	@DisplayName("임베딩 작업에는 만들거나 그대로 쓴 종목, 다시 처리할 종목(①·②), 생성 불가 종목(④)의 수를 돌려준다")
	void generateCountsForEmbeddingJob() {
		givenSources(source("D00001", "더미 지수", null, "더미전자"), source("D00002", "더미 지수2", null, "더미화학"),
			source("D00003", "더미 지수3", null, "더미중공업"), source("D00004", "더미 지수4", null, null),
			delistedSource("D00005", "더미 지수5", null, null));
		givenStates(new EtfEmbeddingState("D00002", EtfEmbeddingText.hash("더미 지수2\n더미화학"), MODEL));
		client.failOn.add("더미 지수3\n더미중공업");

		assertThat(service.generate(BASE_DATE)).isEqualTo(new EmbeddingOutcome(2, 2, 1));
	}

	private void givenSources(EtfEmbeddingSource... sources) {
		when(mapper.findSources()).thenReturn(List.of(sources));
	}

	private void givenStates(EtfEmbeddingState... states) {
		when(mapper.findStates()).thenReturn(List.of(states));
	}

	private static EtfEmbeddingSource source(String ticker, String indexNameKrx, String indexNameEtfro,
		String holdingName) {
		return new EtfEmbeddingSource(ticker, indexNameKrx, indexNameEtfro, holdingName, false);
	}

	private static EtfEmbeddingSource delistedSource(String ticker, String indexNameKrx, String indexNameEtfro,
		String holdingName) {
		return new EtfEmbeddingSource(ticker, indexNameKrx, indexNameEtfro, holdingName, true);
	}

	private List<EtfEmbeddingRow> savedRows() {
		ArgumentCaptor<EtfEmbeddingRow> captor = ArgumentCaptor.forClass(EtfEmbeddingRow.class);
		verify(mapper, atLeast(0)).upsert(captor.capture());
		return captor.getAllValues();
	}

	/** 임베딩 API 대역. 받은 텍스트를 기록하고, 지정한 텍스트에서 실패한다 */
	private static final class FakeEmbeddingClient implements EmbeddingClient {
		private final List<String> texts = new ArrayList<>();
		private final Set<String> failOn = new HashSet<>();
		private String failureMessage = "임베딩 API 오류 응답 status=500";
		private boolean unauthorized;

		@Override
		public float[] embed(String text) {
			texts.add(text);
			if (unauthorized) {
				throw new EmbeddingAuthException("임베딩 API 오류 응답 status=401");
			}
			if (failOn.contains(text)) {
				throw new EmbeddingFailedException(failureMessage);
			}
			return new float[] {1f, 2f};
		}

		@Override
		public String model() {
			return MODEL;
		}
	}
}
