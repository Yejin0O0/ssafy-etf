package com.ssafy.etf.recommendation;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import java.time.Clock;
import java.time.Instant;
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

/** ETF 임베딩 생성 배치 (MVP-L09, ADR 0024). 임베딩 API와 Mapper는 대역으로 바꾼다. */
class EtfEmbeddingServiceTest {
	private static final String MODEL = "text-embedding-3-small";
	private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-12-08T04:00:00Z"), ZoneId.of("Asia/Seoul"));

	private EtfEmbeddingMapper mapper;
	private EtfEmbeddingIndex index;
	private FakeEmbeddingClient client;
	private EtfEmbeddingService service;

	@BeforeEach
	void setUp() {
		mapper = mock(EtfEmbeddingMapper.class);
		client = new FakeEmbeddingClient();
		index = mock(EtfEmbeddingIndex.class);
		service = new EtfEmbeddingService(mapper, client, CLOCK, index);
	}

	@Test
	@DisplayName("임베딩이 없는 ETF는 기초지수명과 구성종목명 텍스트로 임베딩을 만들어 저장한다")
	void createsEmbeddingForEtfWithoutOne() {
		givenSources(source("D00001", "더미 반도체 지수", null, "더미전자"), source("D00001", "더미 반도체 지수", null, "더미화학"));

		EtfEmbeddingBatchResult result = service.generateAll();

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

		service.generateAll();

		var order = inOrder(mapper, index);
		order.verify(mapper).upsert(any());
		order.verify(index).reload();
	}

	@Test
	@DisplayName("KRX 기초지수명이 없으면 ETFro 기초지수명을 쓰고, 둘 다 없으면 구성종목명만으로 만든다")
	void fallsBackToEtfroIndexNameThenHoldingsOnly() {
		givenSources(source("D00001", null, "더미 ETFro 지수", "더미전자"), source("D00002", null, null, "더미화학"));

		service.generateAll();

		assertThat(savedRows()).extracting(EtfEmbeddingRow::inputText)
			.containsExactly("더미 ETFro 지수\n더미전자", "더미화학");
	}

	@Test
	@DisplayName("구성종목명이 없는 ETF는 API를 부르지 않고 저장하지 않으며, 입력 누락(임베딩 없음)으로 나온다")
	void reportsEtfWithoutTextAsMissingInput() {
		givenSources(source("D00001", "더미 지수", null, null), source("D00002", "더미 지수2", null, "더미전자"));

		EtfEmbeddingBatchResult result = service.generateAll();

		assertThat(result.missingInput()).containsExactly("D00001");
		assertThat(client.texts).containsExactly("더미 지수2\n더미전자");
		assertThat(savedRows()).extracting(EtfEmbeddingRow::ticker).containsExactly("D00002");
	}

	@Test
	@DisplayName("입력 텍스트가 바뀐 ETF는 임베딩을 다시 만들어 덮어쓴다")
	void regeneratesWhenTextChanged() {
		givenSources(source("D00001", "더미 지수", null, "더미전자"));
		givenStates(new EtfEmbeddingState("D00001", EtfEmbeddingText.hash("더미 지수\n옛종목"), MODEL));

		EtfEmbeddingBatchResult result = service.generateAll();

		assertThat(savedRows()).extracting(EtfEmbeddingRow::inputText).containsExactly("더미 지수\n더미전자");
		assertThat(result.updated()).isEqualTo(1);
	}

	@Test
	@DisplayName("입력 텍스트가 같은 ETF는 API를 부르지 않고 기존 임베딩을 재사용한다")
	void reusesWhenTextUnchanged() {
		givenSources(source("D00001", "더미 지수", null, "더미전자"));
		givenStates(new EtfEmbeddingState("D00001", EtfEmbeddingText.hash("더미 지수\n더미전자"), MODEL));

		EtfEmbeddingBatchResult result = service.generateAll();

		assertThat(client.texts).isEmpty();
		verify(mapper, never()).upsert(any());
		assertThat(result.reused()).isEqualTo(1);
	}

	@Test
	@DisplayName("텍스트가 같아도 다른 모델로 만든 임베딩은 지금 모델로 다시 만든다")
	void regeneratesWhenModelDiffers() {
		givenSources(source("D00001", "더미 지수", null, "더미전자"));
		givenStates(new EtfEmbeddingState("D00001", EtfEmbeddingText.hash("더미 지수\n더미전자"), "old-model"));

		EtfEmbeddingBatchResult result = service.generateAll();

		assertThat(savedRows()).extracting(EtfEmbeddingRow::model).containsExactly(MODEL);
		assertThat(result.updated()).isEqualTo(1);
	}

	@Test
	@DisplayName("임베딩 API가 한 ETF에서 실패해도 배치는 멈추지 않고 나머지를 저장하며, 실패 종목을 결과에 남긴다")
	void continuesBatchWhenApiFails() {
		givenSources(source("D00001", "더미 지수1", null, "더미전자"), source("D00002", "더미 지수2", null, "더미화학"),
			source("D00003", "더미 지수3", null, "더미바이오"));
		client.failOn.add("더미 지수2\n더미화학");

		EtfEmbeddingBatchResult result = service.generateAll();

		assertThat(result.failed()).containsExactly("D00002");
		assertThat(savedRows()).extracting(EtfEmbeddingRow::ticker).containsExactly("D00001", "D00003");
		assertThat(result.created()).isEqualTo(2);
	}

	@Test
	@DisplayName("재생성에 실패하면 기존 임베딩을 덮어쓰지 않고, 다음 배치에서 다시 시도한다")
	void keepsOldEmbeddingAndRetriesNextBatchWhenRegenerationFails() {
		givenSources(source("D00001", "더미 지수", null, "더미전자"));
		givenStates(new EtfEmbeddingState("D00001", EtfEmbeddingText.hash("더미 지수\n옛종목"), MODEL));
		client.failOn.add("더미 지수\n더미전자");

		EtfEmbeddingBatchResult first = service.generateAll();

		assertThat(first.failed()).containsExactly("D00001");
		verify(mapper, never()).upsert(any());

		client.failOn.clear();
		EtfEmbeddingBatchResult next = service.generateAll();

		assertThat(next.failed()).isEmpty();
		assertThat(next.updated()).isEqualTo(1);
		assertThat(client.texts).containsExactly("더미 지수\n더미전자", "더미 지수\n더미전자");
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

	private List<EtfEmbeddingRow> savedRows() {
		ArgumentCaptor<EtfEmbeddingRow> captor = ArgumentCaptor.forClass(EtfEmbeddingRow.class);
		verify(mapper, atLeast(0)).upsert(captor.capture());
		return captor.getAllValues();
	}

	/** 임베딩 API 대역. 받은 텍스트를 기록하고, 지정한 텍스트에서 실패한다 */
	private static final class FakeEmbeddingClient implements EmbeddingClient {
		private final List<String> texts = new ArrayList<>();
		private final Set<String> failOn = new HashSet<>();

		@Override
		public float[] embed(String text) {
			texts.add(text);
			if (failOn.contains(text)) {
				throw new EmbeddingFailedException("임베딩 API 오류 응답 status=500");
			}
			return new float[] {1f, 2f};
		}

		@Override
		public String model() {
			return MODEL;
		}
	}
}
