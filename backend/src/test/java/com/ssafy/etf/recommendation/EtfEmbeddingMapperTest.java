package com.ssafy.etf.recommendation;

import static org.assertj.core.api.Assertions.*;

import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

import javax.sql.DataSource;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

import com.ssafy.etf.support.DbTest;

/** 임베딩 입력 조회와 저장 SQL을 실제 DB로 확인한다 (MVP-L09, ADR 0024). */
@DbTest
class EtfEmbeddingMapperTest {
	private static final Timestamp NOW = Timestamp.from(Instant.parse("2026-12-08T00:00:00Z"));

	@Autowired
	private EtfEmbeddingMapper mapper;
	@Autowired
	private DataSource dataSource;

	private JdbcTemplate jdbc;

	@BeforeEach
	void setUp() {
		jdbc = new JdbcTemplate(dataSource);
	}

	@Test
	@DisplayName("상장 ETF의 기초지수명과 현금·파생을 뺀 구성종목명을 순위대로 읽고, 한글명이 없으면 원래 이름을 쓴다")
	void readsListedEtfHoldingsByRankWithoutCash() {
		etf("E90001", "LISTED", "KRX 지수", "ETFro 지수");
		holding("E90001", 3, "Corp C", "", false);
		holding("E90001", 1, "Corp A", "종목A", false);
		holding("E90001", 2, "Cash", "원화예금", true);

		assertThat(sourcesOf("E90001")).containsExactly(
			new EtfEmbeddingSource("E90001", "KRX 지수", "ETFro 지수", "종목A"),
			new EtfEmbeddingSource("E90001", "KRX 지수", "ETFro 지수", "Corp C"));
	}

	@Test
	@DisplayName("구성종목이 없는 상장 ETF도 구성종목명 없이 한 행으로 읽고, 상장폐지 ETF는 읽지 않는다")
	void readsEtfWithoutHoldingsAndSkipsDelisted() {
		etf("E90002", "LISTED", null, null);
		etf("E90003", "DELISTED", "KRX 지수", null);
		holding("E90003", 1, "Corp A", "종목A", false);

		assertThat(sourcesOf("E90002")).containsExactly(new EtfEmbeddingSource("E90002", null, null, null));
		assertThat(sourcesOf("E90003")).isEmpty();
	}

	@Test
	@DisplayName("임베딩을 새로 넣고, 같은 종목은 덮어쓴다. 벡터는 그대로 읽힌다")
	void insertsThenOverwritesEmbedding() {
		etf("E90004", "LISTED", "KRX 지수", null);
		mapper.upsert(row("E90004", new float[] {1f, -2f}, "옛 텍스트", LocalDateTime.of(2026, 12, 7, 13, 0)));
		mapper.upsert(row("E90004", new float[] {0.5f}, "새 텍스트", LocalDateTime.of(2026, 12, 8, 13, 0)));

		Map<String, Object> saved = jdbc.queryForMap("SELECT * FROM etf_embedding WHERE ticker = 'E90004'");
		assertThat(saved).containsEntry("input_text", "새 텍스트")
			.containsEntry("text_hash", EtfEmbeddingText.hash("새 텍스트"))
			.containsEntry("model", "text-embedding-3-small");
		assertThat(EtfEmbeddingVector.fromBytes((byte[])saved.get("vector"))).containsExactly(0.5f);
		assertThat(mapper.findStates()).filteredOn(state -> state.ticker().equals("E90004"))
			.containsExactly(new EtfEmbeddingState("E90004", EtfEmbeddingText.hash("새 텍스트"), "text-embedding-3-small"));
	}

	private List<EtfEmbeddingSource> sourcesOf(String ticker) {
		return mapper.findSources().stream().filter(source -> source.ticker().equals(ticker)).toList();
	}

	private void etf(String ticker, String status, String indexNameKrx, String indexNameEtfro) {
		jdbc.update("INSERT INTO etf (ticker, name, index_name_krx, index_name_etfro, listing_status, created_at, "
			+ "updated_at) VALUES (?, ?, ?, ?, ?, ?, ?)", ticker, "테스트 " + ticker, indexNameKrx, indexNameEtfro, status,
			NOW, NOW);
	}

	private void holding(String ticker, int rank, String name, String nameKo, boolean cash) {
		jdbc.update("INSERT INTO etf_holding (ticker, holding_rank, name, name_ko, is_cash_or_derivative) "
			+ "VALUES (?, ?, ?, ?, ?)", ticker, rank, name, nameKo, cash);
	}

	private static EtfEmbeddingRow row(String ticker, float[] vector, String text, LocalDateTime createdAt) {
		return new EtfEmbeddingRow(ticker, EtfEmbeddingVector.toBytes(vector), text, EtfEmbeddingText.hash(text),
			"text-embedding-3-small", createdAt);
	}
}
