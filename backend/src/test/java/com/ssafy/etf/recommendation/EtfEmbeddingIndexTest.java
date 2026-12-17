package com.ssafy.etf.recommendation;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataAccessResourceFailureException;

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

		assertThat(index.snapshot().find("OK0001"))
			.hasValueSatisfying(unit -> assertThat(unit).containsExactly(0.6f, 0.8f));
		assertThat(index.snapshot().find("BAD001")).isEmpty();
		assertThat(index.snapshot().find("BAD002")).isEmpty();
		assertThat(index.snapshot().find("BAD003")).isEmpty();
		assertThat(index.snapshot().find("BAD004")).isEmpty();
	}

	@Test
	@DisplayName("한 번 잡은 스냅샷은 다시 읽은 뒤에도 바꾸기 전 벡터를 그대로 돌려준다")
	void snapshotKeepsVectorsAcrossReload() {
		EtfEmbeddingMapper mapper = mock(EtfEmbeddingMapper.class);
		when(mapper.findVectors(MODEL))
			.thenReturn(List.of(row("OK0001", EtfEmbeddingVector.toBytes(new float[] {1f, 0f}))))
			.thenReturn(List.of(row("OK0001", EtfEmbeddingVector.toBytes(new float[] {0f, 1f}))));
		EtfEmbeddingIndex index = new EtfEmbeddingIndex(mapper, MODEL, 2);
		index.reload();
		EtfEmbeddingIndex.Snapshot before = index.snapshot();

		index.reload();

		assertThat(before.find("OK0001")).hasValueSatisfying(unit -> assertThat(unit).containsExactly(1f, 0f));
		assertThat(index.snapshot().find("OK0001"))
			.hasValueSatisfying(unit -> assertThat(unit).containsExactly(0f, 1f));
	}

	@Test
	@DisplayName("다시 읽을 때마다 인덱스 버전이 바뀌고, 잡은 스냅샷은 그때의 버전을 지닌다 (ADR 0036 interpretationKey)")
	void versionChangesOnEveryReload() {
		EtfEmbeddingMapper mapper = mock(EtfEmbeddingMapper.class);
		when(mapper.findVectors(MODEL)).thenReturn(List.of());
		EtfEmbeddingIndex index = new EtfEmbeddingIndex(mapper, MODEL, 2);
		index.reload();
		EtfEmbeddingIndex.Snapshot before = index.snapshot();

		index.reload();

		assertThat(index.snapshot().version()).isNotEqualTo(before.version());
		assertThat(before.version()).isEqualTo(before.version());
	}

	@Test
	@DisplayName("서버를 다시 띄워도 인덱스 버전이 이전 프로세스의 버전과 겹치지 않는다 (ADR 0036 interpretationKey)")
	void versionDiffersAcrossInstances() {
		EtfEmbeddingMapper mapper = mock(EtfEmbeddingMapper.class);
		when(mapper.findVectors(MODEL)).thenReturn(List.of());
		EtfEmbeddingIndex beforeRestart = new EtfEmbeddingIndex(mapper, MODEL, 2);
		EtfEmbeddingIndex afterRestart = new EtfEmbeddingIndex(mapper, MODEL, 2);
		beforeRestart.reload();
		afterRestart.reload();

		assertThat(afterRestart.snapshot().version()).isNotEqualTo(beforeRestart.snapshot().version());
	}

	@Test
	@DisplayName("검색어 벡터와의 유사도는 길이를 1로 맞춘 코사인 값이고, 임베딩이 없는 ETF는 빈 값이다 (MVP-L10)")
	void similarityToQueryVector() {
		EtfEmbeddingMapper mapper = mock(EtfEmbeddingMapper.class);
		when(mapper.findVectors(MODEL))
			.thenReturn(List.of(row("OK0001", EtfEmbeddingVector.toBytes(new float[] {3f, 4f}))));
		EtfEmbeddingIndex index = new EtfEmbeddingIndex(mapper, MODEL, 2);
		index.reload();
		float[] query = EtfEmbeddingIndex.normalize(new float[] {10f, 0f});

		assertThat(index.snapshot().similarity("OK0001", query)).hasValueCloseTo(0.6, within(1e-6));
		assertThat(index.snapshot().similarity("NONE01", query)).isEmpty();
	}

	@Test
	@DisplayName("임베딩 작업 뒤의 다시 읽기는 DB 오류를 던지고 이전 벡터를 그대로 둔다")
	void reloadOrThrowPropagatesLoadFailure() {
		EtfEmbeddingMapper mapper = mock(EtfEmbeddingMapper.class);
		when(mapper.findVectors(MODEL))
			.thenReturn(List.of(row("OK0001", EtfEmbeddingVector.toBytes(new float[] {1f, 0f}))))
			.thenThrow(new DataAccessResourceFailureException("DB 연결 실패"));
		EtfEmbeddingIndex index = new EtfEmbeddingIndex(mapper, MODEL, 2);
		index.reload();

		assertThatThrownBy(index::reloadOrThrow).isInstanceOf(DataAccessResourceFailureException.class);

		assertThat(index.snapshot().find("OK0001")).isPresent();
	}

	@Test
	@DisplayName("임베딩 조회가 DB 오류로 실패하면 예외를 던지지 않고 이전 벡터를 그대로 둔다")
	void keepsPreviousVectorsWhenLoadFails() {
		EtfEmbeddingMapper mapper = mock(EtfEmbeddingMapper.class);
		when(mapper.findVectors(MODEL))
			.thenReturn(List.of(row("OK0001", EtfEmbeddingVector.toBytes(new float[] {1f, 0f}))))
			.thenThrow(new DataAccessResourceFailureException("DB 연결 실패"));
		EtfEmbeddingIndex index = new EtfEmbeddingIndex(mapper, MODEL, 2);
		index.reload();

		assertThatNoException().isThrownBy(index::reload);

		assertThat(index.snapshot().find("OK0001")).isPresent();
	}

	@Test
	@DisplayName("서버 시작 때 임베딩 조회가 실패해도 서버는 뜨고, 임베딩이 없는 상태로 둔다")
	void startsEmptyWhenFirstLoadFails() {
		EtfEmbeddingMapper mapper = mock(EtfEmbeddingMapper.class);
		when(mapper.findVectors(MODEL)).thenThrow(new DataAccessResourceFailureException("DB 연결 실패"));
		EtfEmbeddingIndex index = new EtfEmbeddingIndex(mapper, MODEL, 2);

		assertThatNoException().isThrownBy(index::reload);

		assertThat(index.snapshot().find("OK0001")).isEmpty();
	}

	private static EtfEmbeddingVectorRow row(String ticker, byte[] vector) {
		return new EtfEmbeddingVectorRow(ticker, vector);
	}
}
