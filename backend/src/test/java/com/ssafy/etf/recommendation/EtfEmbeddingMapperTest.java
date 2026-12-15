package com.ssafy.etf.recommendation;

import static org.assertj.core.api.Assertions.*;

import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

import javax.sql.DataSource;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

import com.ssafy.etf.datacollect.BatchErrorType;
import com.ssafy.etf.support.DbTest;

/** 임베딩 입력 조회와 저장 SQL을 실제 DB로 확인한다 (MVP-L09, ADR 0024). */
@DbTest
class EtfEmbeddingMapperTest {
	private static final Timestamp NOW = Timestamp.from(Instant.parse("2026-12-08T00:00:00Z"));
	private static final LocalDateTime NOW_LDT = LocalDateTime.of(2026, 12, 8, 0, 0);
	private static final LocalDate DAY0 = LocalDate.of(2026, 12, 1);
	private static final LocalDate DAY1 = LocalDate.of(2026, 12, 2);
	private static final LocalDate DAY2 = LocalDate.of(2026, 12, 3);
	private static final LocalDate DAY3 = LocalDate.of(2026, 12, 4);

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
	@DisplayName("상장 ETF는 ETFro 마지막 성공일의 스냅샷만 순위대로 읽는다")
	void readsListedSnapshotOnEtfroLastSuccessDate() {
		publish(DAY3);
		etf("T90001", "LISTED", "KRX 지수", "ETFro 지수", DAY2, null);
		snapshot("T90001", DAY1, 1, "테스트 종목 옛날", "C1");
		snapshot("T90001", DAY2, 2, "테스트 종목 B", "C2");
		snapshot("T90001", DAY2, 1, "테스트 종목 A", "C1");
		snapshot("T90001", DAY3, 1, "테스트 종목 새것", "C1");

		assertThat(sourcesOf("T90001")).containsExactly(
			listed("T90001", "KRX 지수", "ETFro 지수", "테스트 종목 A"),
			listed("T90001", "KRX 지수", "ETFro 지수", "테스트 종목 B"));
	}

	@Test
	@DisplayName("상장 ETF의 ETFro 마지막 성공일에 스냅샷이 없으면 이전 날짜로 내려가지 않고 구성종목명 없이 한 행으로 읽는다")
	void listedWithoutLatestSnapshotHasNoHoldingNames() {
		publish(DAY3);
		etf("T90001", "LISTED", null, null, DAY2, null);
		snapshot("T90001", DAY1, 1, "테스트 종목 A", "C1");

		assertThat(sourcesOf("T90001")).containsExactly(listed("T90001", null, null, null));
	}

	@Test
	@DisplayName("상장폐지 ETF는 공개 기준일 이하 가장 최근 스냅샷을 읽고, 공개 기준일 뒤의 스냅샷은 읽지 않는다")
	void readsDelistedLatestSnapshotUpToPublishedBaseDate() {
		publish(DAY2);
		etf("T90001", "DELISTED", "KRX 지수", null, DAY2, DAY2);
		snapshot("T90001", DAY0, 1, "테스트 종목 옛날", "C1");
		snapshot("T90001", DAY1, 1, "테스트 종목 A", "C1");
		snapshot("T90001", DAY3, 1, "테스트 종목 공개 전", "C1");

		assertThat(sourcesOf("T90001")).containsExactly(delisted("T90001", "KRX 지수", null, "테스트 종목 A"));
	}

	@Test
	@DisplayName("상장폐지 ETF의 가장 최근 스냅샷에 현금·파생 행만 있으면 쓸 이름이 있는 그 이전 스냅샷을 읽는다")
	void readsDelistedEarlierSnapshotWhenLatestHasOnlyCashRows() {
		publish(DAY2);
		etf("T90001", "DELISTED", null, null, DAY2, DAY2);
		snapshot("T90001", DAY1, 1, "테스트 종목 A", "C1");
		snapshot("T90001", DAY2, 1, "테스트 원화현금", "C1");

		assertThat(sourcesOf("T90001")).containsExactly(delisted("T90001", null, null, "테스트 종목 A"));
	}

	@Test
	@DisplayName("스냅샷에서 코드가 비었거나 이름에 현금·설정현금액이 든 행은 빼고, 이름에 선물만 든 행은 남긴다")
	void excludesCashRowsButKeepsFuturesNames() {
		publish(DAY2);
		etf("T90001", "LISTED", null, null, DAY2, null);
		snapshot("T90001", DAY2, 1, "테스트 종목 A", "C1");
		snapshot("T90001", DAY2, 2, "테스트 원화현금", "C2");
		snapshot("T90001", DAY2, 3, "테스트 설정현금액", "C3");
		snapshot("T90001", DAY2, 4, "테스트 종목 코드 없음", null);
		snapshot("T90001", DAY2, 5, "테스트 종목 코드 빈칸", " ");
		snapshot("T90001", DAY2, 6, "테스트 선물 ETF", "C6");

		assertThat(sourcesOf("T90001")).extracting(EtfEmbeddingSource::holdingName)
			.containsExactly("테스트 종목 A", "테스트 선물 ETF");
	}

	@Test
	@DisplayName("임베딩이 있는 상장폐지 ETF는 읽지 않는다")
	void skipsDelistedEtfWithEmbedding() {
		publish(DAY2);
		etf("T90001", "DELISTED", "KRX 지수", null, DAY1, DAY2);
		snapshot("T90001", DAY1, 1, "테스트 종목 A", "C1");
		mapper.upsert(row("T90001", new float[] {1f}, "옛 텍스트", LocalDateTime.of(2026, 12, 1, 13, 0)));

		assertThat(sourcesOf("T90001")).isEmpty();
	}

	@Test
	@DisplayName("지금 폐지 기간(감지일 이상)의 생성 불가 행이 있는 상장폐지 ETF는 읽지 않는다")
	void skipsDelistedWithImpossibleRowInCurrentDelistingPeriod() {
		publish(DAY3);
		etf("T90001", "DELISTED", null, null, DAY1, DAY2);
		failedItem("T90001", DAY2, "VALIDATION");

		assertThat(sourcesOf("T90001")).isEmpty();
	}

	@Test
	@DisplayName("감지일보다 앞선 생성 불가 행만 있는 상장폐지 ETF는 다시 읽는다")
	void readsDelistedWithImpossibleRowOnlyBeforeDetection() {
		publish(DAY3);
		etf("T90001", "DELISTED", null, null, DAY2, DAY3);
		snapshot("T90001", DAY2, 1, "테스트 종목 A", "C1");
		failedItem("T90001", DAY1, "VALIDATION");

		assertThat(sourcesOf("T90001")).containsExactly(delisted("T90001", null, null, "테스트 종목 A"));
	}

	@Test
	@DisplayName("되돌리기로 상장 상태가 된 ETF는 생성 불가 행이 있어도 상장 ETF로 읽는다")
	void relistedEtfIsReadAsListedDespiteImpossibleRow() {
		publish(DAY3);
		etf("T90001", "LISTED", null, null, DAY3, null);
		snapshot("T90001", DAY3, 1, "테스트 종목 A", "C1");
		failedItem("T90001", DAY2, "VALIDATION");

		assertThat(sourcesOf("T90001")).containsExactly(listed("T90001", null, null, "테스트 종목 A"));
	}

	@Test
	@DisplayName("임베딩이 있는 상장폐지 ETF의 재시도 가능한 실패 행(①·②)만 지운다")
	void clearsRetryableRowsOfDelistedEtfWithEmbedding() {
		etf("T90001", "DELISTED", null, null, DAY1, DAY2);
		mapper.upsert(row("T90001", new float[] {1f}, "옛 텍스트", LocalDateTime.of(2026, 12, 1, 13, 0)));
		failedItem("T90001", DAY1, "NOT_REFLECTED");
		failedItem("T90001", DAY0, "TRANSIENT_CALL");
		etf("T90002", "DELISTED", null, null, DAY1, DAY2);
		failedItem("T90002", DAY1, "TRANSIENT_CALL");
		etf("T90003", "LISTED", null, null, DAY1, null);
		mapper.upsert(row("T90003", new float[] {1f}, "옛 텍스트", LocalDateTime.of(2026, 12, 1, 13, 0)));
		failedItem("T90003", DAY1, "NOT_REFLECTED");

		mapper.deleteRetryableFailedItemsOfDelistedWithEmbedding();

		assertThat(failedRows("T90001")).isEmpty();
		assertThat(failedRows("T90002")).containsExactly(DAY1 + " TRANSIENT_CALL");
		assertThat(failedRows("T90003")).containsExactly(DAY1 + " NOT_REFLECTED");
	}

	@Test
	@DisplayName("재시도 가능한 실패 행을 기록하면 그 종목의 다른 기준일 ①·② 행은 지우고 최신 기준일 하나만 남긴다")
	void retryableRowKeepsOnlyLatestBaseDate() {
		failedItem("T90001", DAY0, "TRANSIENT_CALL");
		failedItem("T90001", DAY1, "NOT_REFLECTED");
		failedItem("T90001", DAY1.minusDays(10), "VALIDATION");
		failedItem("T90002", DAY1, "NOT_REFLECTED");

		mapper.replaceRetryableFailedItem(DAY2, "T90001", BatchErrorType.NOT_REFLECTED, "입력 누락", NOW_LDT);

		assertThat(failedRows("T90001")).containsExactly(DAY1.minusDays(10) + " VALIDATION", DAY2 + " NOT_REFLECTED");
		assertThat(failedRows("T90002")).containsExactly(DAY1 + " NOT_REFLECTED");
	}

	@Test
	@DisplayName("같은 기준일에 다시 실패하면 유형·사유만 바꾸고 처음 실패한 시각을 유지한다")
	void keepsFirstFailureTimeOnSameBaseDate() {
		failedItem("T90001", DAY2, "TRANSIENT_CALL");
		failedItem("T90002", DAY2, "VALIDATION");
		LocalDateTime first = createdAt("T90001");

		mapper.replaceRetryableFailedItem(DAY2, "T90001", BatchErrorType.NOT_REFLECTED, "입력 누락",
			NOW_LDT.plusDays(1));
		mapper.recordGenerationImpossible(DAY2, "T90002", "생성 불가: 사유", NOW_LDT.plusDays(1));

		assertThat(failedRows("T90001")).containsExactly(DAY2 + " NOT_REFLECTED");
		assertThat(createdAt("T90001")).isEqualTo(first);
		assertThat(failedRows("T90002")).containsExactly(DAY2 + " VALIDATION");
		assertThat(createdAt("T90002")).isEqualTo(first);
	}

	@Test
	@DisplayName("생성 불가를 기록하면 그 종목의 ①·② 행을 지우고 ④ 행을 남긴다")
	void recordsGenerationImpossibleAndClearsRetryableRows() {
		failedItem("T90001", DAY0, "TRANSIENT_CALL");

		mapper.recordGenerationImpossible(DAY2, "T90001", "생성 불가: 사유", NOW_LDT);

		assertThat(failedRows("T90001")).containsExactly(DAY2 + " VALIDATION");
		assertThat(jdbc.queryForObject("SELECT error_message FROM batch_failed_item WHERE ticker = 'T90001'",
			String.class)).isEqualTo("생성 불가: 사유");
	}

	@Test
	@DisplayName("성공하면 그 종목의 EMBEDDING 행을 기준일과 관계없이 모두 지우고, 재사용이면 ①·② 행만 지운다")
	void deletesEmbeddingRowsOfTicker() {
		failedItem("T90001", DAY0, "TRANSIENT_CALL");
		failedItem("T90001", DAY1, "VALIDATION");
		failedItem("T90002", DAY0, "NOT_REFLECTED");
		failedItem("T90002", DAY1, "VALIDATION");
		jdbc.update("INSERT INTO batch_failed_item (job_name, base_date, ticker, error_type, created_at) "
			+ "VALUES ('ETFRO_DAILY', ?, 'T90001', 'TRANSIENT_CALL', ?)", DAY0, NOW);

		mapper.deleteFailedItems("T90001");
		mapper.deleteRetryableFailedItems("T90002");

		assertThat(failedRows("T90001")).isEmpty();
		assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM batch_failed_item WHERE ticker = 'T90001'",
			Integer.class)).isOne();
		assertThat(failedRows("T90002")).containsExactly(DAY1 + " VALIDATION");
	}

	@Test
	@DisplayName("임베딩을 새로 넣고, 같은 종목은 덮어쓴다. 벡터는 그대로 읽힌다")
	void insertsThenOverwritesEmbedding() {
		etf("T90004", "LISTED", "KRX 지수", null, null, null);
		mapper.upsert(row("T90004", new float[] {1f, -2f}, "옛 텍스트", LocalDateTime.of(2026, 12, 7, 13, 0)));
		mapper.upsert(row("T90004", new float[] {0.5f}, "새 텍스트", LocalDateTime.of(2026, 12, 8, 13, 0)));

		Map<String, Object> saved = jdbc.queryForMap("SELECT * FROM etf_embedding WHERE ticker = 'T90004'");
		assertThat(saved).containsEntry("input_text", "새 텍스트")
			.containsEntry("text_hash", EtfEmbeddingText.hash("새 텍스트"))
			.containsEntry("model", "text-embedding-3-small");
		assertThat(EtfEmbeddingVector.fromBytes((byte[])saved.get("vector"))).containsExactly(0.5f);
		assertThat(mapper.findStates()).filteredOn(state -> state.ticker().equals("T90004"))
			.containsExactly(new EtfEmbeddingState("T90004", EtfEmbeddingText.hash("새 텍스트"), "text-embedding-3-small"));
	}

	private List<EtfEmbeddingSource> sourcesOf(String ticker) {
		return mapper.findSources().stream().filter(source -> source.ticker().equals(ticker)).toList();
	}

	private void etf(String ticker, String status, String indexNameKrx, String indexNameEtfro,
		LocalDate etfroLastSuccessDate, LocalDate delistedDetectedOn) {
		jdbc.update("INSERT INTO etf (ticker, name, index_name_krx, index_name_etfro, etfro_last_success_date, "
			+ "listing_status, delisted_detected_on, created_at, updated_at) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)",
			ticker,
			"테스트 " + ticker, indexNameKrx, indexNameEtfro, etfroLastSuccessDate, status, delistedDetectedOn, NOW, NOW);
	}

	private void snapshot(String ticker, LocalDate baseDate, int rank, String name, String code) {
		jdbc.update("INSERT INTO etf_holding_top10_snapshot (ticker, base_date, holding_rank, name, code) "
			+ "VALUES (?, ?, ?, ?, ?)", ticker, baseDate, rank, name, code);
	}

	private void publish(LocalDate baseDate) {
		jdbc.update("INSERT INTO publish_state (id, published_base_date, published_at) VALUES (1, ?, ?) AS s "
			+ "ON DUPLICATE KEY UPDATE published_base_date = s.published_base_date", baseDate, NOW);
	}

	private void failedItem(String ticker, LocalDate baseDate, String errorType) {
		jdbc.update("INSERT INTO batch_failed_item (job_name, base_date, ticker, error_type, created_at) "
			+ "VALUES ('EMBEDDING', ?, ?, ?, ?)", baseDate, ticker, errorType, NOW);
	}

	private LocalDateTime createdAt(String ticker) {
		return jdbc.queryForObject(
			"SELECT created_at FROM batch_failed_item WHERE job_name = 'EMBEDDING' AND ticker = ?",
			LocalDateTime.class, ticker);
	}

	private List<String> failedRows(String ticker) {
		return jdbc.queryForList("SELECT CONCAT(base_date, ' ', error_type) FROM batch_failed_item "
			+ "WHERE job_name = 'EMBEDDING' AND ticker = ? ORDER BY base_date", String.class, ticker);
	}

	private static EtfEmbeddingSource listed(String ticker, String indexNameKrx, String indexNameEtfro,
		String holdingName) {
		return new EtfEmbeddingSource(ticker, indexNameKrx, indexNameEtfro, holdingName, false);
	}

	private static EtfEmbeddingSource delisted(String ticker, String indexNameKrx, String indexNameEtfro,
		String holdingName) {
		return new EtfEmbeddingSource(ticker, indexNameKrx, indexNameEtfro, holdingName, true);
	}

	private static EtfEmbeddingRow row(String ticker, float[] vector, String text, LocalDateTime createdAt) {
		return new EtfEmbeddingRow(ticker, EtfEmbeddingVector.toBytes(vector), text, EtfEmbeddingText.hash(text),
			"text-embedding-3-small", createdAt);
	}
}
