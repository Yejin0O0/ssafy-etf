package com.ssafy.etf.recommendation;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** 메모리의 ETF 임베딩 (ADR 0024, Issue #163). */
class EtfEmbeddingIndexTest {
	private static final String MODEL = "text-embedding-3-small";

	@Test
	@DisplayName("읽을 수 없는 벡터(길이 오류, 영벡터, 비유한 값, 다른 차원)는 빼고 나머지를 올린다")
	void skipsUnusableVectors() {
		EtfEmbeddingMapper mapper = mock(EtfEmbeddingMapper.class);
		when(mapper.findVectors(MODEL))
			.thenReturn(List.of(row("OK0001", EtfEmbeddingVector.toBytes(new float[] {3f, 4f})),
				row("BAD001", new byte[] {1, 2, 3}), row("BAD002", EtfEmbeddingVector.toBytes(new float[] {0f, 0f})),
				row("BAD003", EtfEmbeddingVector.toBytes(new float[] {Float.NaN, 1f})),
				row("BAD004", EtfEmbeddingVector.toBytes(new float[] {1f, 0f, 0f}))));
		EtfEmbeddingIndex index = new EtfEmbeddingIndex(mapper, MODEL, 2);

		index.reload();

		assertThat(index.find("OK0001")).hasValueSatisfying(unit -> assertThat(unit).containsExactly(0.6f, 0.8f));
		assertThat(index.find("BAD001")).isEmpty();
		assertThat(index.find("BAD002")).isEmpty();
		assertThat(index.find("BAD003")).isEmpty();
		assertThat(index.find("BAD004")).isEmpty();
	}

	private static EtfEmbeddingVectorRow row(String ticker, byte[] vector) {
		return new EtfEmbeddingVectorRow(ticker, vector);
	}
}
