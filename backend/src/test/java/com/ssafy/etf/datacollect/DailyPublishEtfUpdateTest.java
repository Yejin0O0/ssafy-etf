package com.ssafy.etf.datacollect;

import static org.assertj.core.api.Assertions.*;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

import javax.sql.DataSource;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;

import com.ssafy.etf.support.DbTest;
import com.ssafy.etf.support.MutableClock;
import com.ssafy.etf.updates.EtfChangeUpdateService;
import com.ssafy.etf.updates.TemplateUpdateWriter;

/**
 * 공개 트랜잭션에서 만드는 ETF 자체 변화 소식 (UPD-07 보충 '받는 유형', data-pipeline.md 'ETF 소식 수집', Issue #350). 종목코드(908xxx)·이름·수치·
 * 날짜(2097년)는 가짜 값이다.
 */
@DbTest
@Import({DailyPublishService.class, DailyPublishWriter.class, ClosingPriceSnapshotService.class,
	BatchRunLogService.class, EtfChangeUpdateService.class, TemplateUpdateWriter.class,
	DailyPublishEtfUpdateTest.Config.class})
class DailyPublishEtfUpdateTest {

	private static final LocalDate PREVIOUS = LocalDate.of(2097, 3, 5);
	private static final LocalDate TARGET = LocalDate.of(2097, 3, 6);
	private static final LocalDate NEXT = LocalDate.of(2097, 3, 9);
	private static final LocalDateTime CREATED = LocalDateTime.of(2097, 1, 2, 0, 0);
	private static final LocalDateTime UPDATED = LocalDateTime.of(2097, 3, 6, 23, 0);

	private static final String KEPT = "908201";
	private static final String OTHER = "908202";

	@Autowired
	private DailyPublishService service;
	@Autowired
	private BatchRunLogService logService;
	@Autowired
	private DataSource dataSource;

	private JdbcTemplate jdbc;

	@TestConfiguration
	static class Config {

		@Bean
		MutableClock clock() {
			return new MutableClock(Instant.parse("2097-03-06T23:30:00Z"));
		}
	}

	@BeforeEach
	void setUp() {
		jdbc = new JdbcTemplate(dataSource);
		publishState(PREVIOUS);
	}

	@Test
	@DisplayName("보수가 바뀐 ETF는 보수 변경 소식이 생기고, 공개 테이블에 보수가 없던 ETF(이전 값 없음)는 소식이 없다")
	void createsFeeChangeUpdateOnlyWhenBeforeValueExists() {
		published(KEPT, "가짜 ETF", null);
		staged(KEPT, "가짜 ETF", null, "LISTED");
		publishedFee(KEPT, "0.500000", "0.600000");
		stagedFee(KEPT, "0.450000", "0.600000");
		published(OTHER, "보수 없던 ETF", null);
		staged(OTHER, "보수 없던 ETF", null, "LISTED");
		stagedFee(OTHER, "0.300000", null);

		publishTarget();

		assertThat(items("FEE_CHANGE")).singleElement().satisfies(item -> {
			assertThat(item).containsEntry("source_key", "FEE_CHANGE:" + KEPT + ":2097-03-06")
				.containsEntry("etf_ticker", KEPT).containsEntry("title", "가짜 ETF 보수 변경")
				.containsEntry("target_kind", "ETF").containsEntry("status", "EXPLAINED")
				.containsEntry("source_url", "/etf/" + KEPT).containsEntry("generator", "TEMPLATE")
				.containsEntry("summary", "가짜 ETF의 총보수가 연 0.5%에서 연 0.45%로 바뀌었어요.");
			assertThat(item.get("published_date")).isEqualTo(java.sql.Date.valueOf(TARGET));
		});
		assertThat(jdbc.queryForObject("""
			SELECT last_success_date FROM update_source_state WHERE source = 'ETF'
			""", LocalDate.class)).isEqualTo(TARGET);
	}

	@Test
	@ExtendWith(OutputCaptureExtension.class)
	@DisplayName("소식 하나를 만들다 실패해도 그 소식만 건너뛰고 공개와 다른 소식은 그대로 커밋된다")
	void skipsFailedUpdateWithoutStoppingPublish(CapturedOutput output) {
		published(KEPT, "가짜 ETF", null);
		staged(KEPT, "가짜 ETF", null, "LISTED");
		publishedFee(KEPT, "0.500000", "0.600000");
		stagedFee(KEPT, "0.450000", "0.600000");
		published(OTHER, "깨진 보수 ETF", null);
		staged(OTHER, "깨진 보수 ETF", null, "LISTED");
		jdbc.update("""
			INSERT INTO etf_fee_change (ticker, base_date, before_value, after_value, created_at)
			VALUES (?, ?, '{"total_fee": "숫자 아님"}', '{"total_fee": 0.1}', ?)
			""", OTHER, TARGET, CREATED);

		publishTarget();

		assertThat(items("FEE_CHANGE")).singleElement()
			.satisfies(item -> assertThat(item).containsEntry("etf_ticker", KEPT));
		assertThat(jdbc.queryForObject("SELECT published_base_date FROM publish_state WHERE id = 1", LocalDate.class))
			.isEqualTo(TARGET);
		assertThat(output).contains("ERROR").contains("type=FEE_CHANGE").contains("ticker=" + OTHER)
			.doesNotContain("숫자 아님");
	}

	@Test
	@DisplayName("대소문자만 바뀐 이름은 이름 변경이다")
	void treatsCaseOnlyChangeAsNameChange() {
		published(KEPT, "KODEX 가짜", null);
		staged(KEPT, "Kodex 가짜", null, "LISTED");

		publishTarget();

		assertThat(items("NAME_CHANGE")).singleElement()
			.satisfies(item -> assertThat(item).containsEntry("summary", "'KODEX 가짜'의 이름이 'Kodex 가짜'로 바뀌었어요."));
	}

	@Test
	@DisplayName("기초지수·이름이 바뀌면 etf_info_change 행과 소식이 각각 생긴다")
	void recordsInfoChangeAndUpdateForIndexAndName() {
		published(KEPT, "이전 이름", "KRX 가짜 지수");
		staged(KEPT, "새 이름", "KRX 새 지수", "LISTED");

		publishTarget();

		assertThat(jdbc.queryForList("""
			SELECT field, before_value, after_value FROM etf_info_change WHERE ticker = ? AND base_date = ?
			ORDER BY field
			""", KEPT, TARGET)).containsExactly(
			Map.of("field", "INDEX_NAME", "before_value", "KRX 가짜 지수", "after_value", "KRX 새 지수"),
			Map.of("field", "NAME", "before_value", "이전 이름", "after_value", "새 이름"));
		assertThat(items("INDEX_CHANGE")).singleElement().satisfies(item -> assertThat(item)
			.containsEntry("source_key", "INDEX_CHANGE:" + KEPT + ":2097-03-06")
			.containsEntry("title", "새 이름 기초지수 변경")
			.containsEntry("summary", "새 이름이 따라가는 지수가 'KRX 가짜 지수'에서 'KRX 새 지수'로 바뀌었어요."));
		assertThat(items("NAME_CHANGE")).singleElement().satisfies(item -> assertThat(item)
			.containsEntry("title", "새 이름 이름 변경")
			.containsEntry("summary", "'이전 이름'의 이름이 '새 이름'으로 바뀌었어요."));
	}

	@Test
	@DisplayName("공백만 다르거나 이전 값이 없으면 etf_info_change 행도 소식도 없다")
	void ignoresWhitespaceOnlyChange() {
		published(KEPT, "가짜  ETF", "KRX200");
		staged(KEPT, " 가짜 ETF", "KRX 200", "LISTED");
		published(OTHER, "다른 ETF", null);
		staged(OTHER, "다른 ETF", "KRX 새 지수", "LISTED");

		publishTarget();

		assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM etf_info_change WHERE ticker IN (?, ?)",
			Integer.class, KEPT, OTHER)).isZero();
		assertThat(items("INDEX_CHANGE")).isEmpty();
		assertThat(items("NAME_CHANGE")).isEmpty();
	}

	@Test
	@DisplayName("새 지급기준일의 분배금은 소식이 되고, 금액만 고친 기존 행과 처음 공개되는 ETF의 분배금은 소식이 아니다")
	void createsDistributionUpdateOnlyForNewRecordDate() {
		published(KEPT, "가짜 ETF", null);
		staged(KEPT, "가짜 ETF", null, "LISTED");
		publishedDistribution(KEPT, LocalDate.of(2097, 2, 27), "50.00", null);
		stagedDistribution(KEPT, LocalDate.of(2097, 2, 27), "55.00", null);
		stagedDistribution(KEPT, LocalDate.of(2097, 3, 3), "1250.00", LocalDate.of(2097, 3, 5));
		staged(OTHER, "신규 ETF", null, "LISTED");
		stagedDistribution(OTHER, LocalDate.of(2097, 3, 3), "30.00", null);

		publishTarget();

		assertThat(items("DISTRIBUTION")).singleElement().satisfies(item -> {
			assertThat(item).containsEntry("source_key", "DISTRIBUTION:" + KEPT + ":2097-03-03")
				.containsEntry("title", "가짜 ETF 분배금 1,250원")
				.containsEntry("summary", "가짜 ETF가 1주당 분배금 1,250원을 정했어요.");
			assertThat(item.get("published_date")).isEqualTo(java.sql.Date.valueOf(TARGET));
		});
	}

	@Test
	@DisplayName("금액 없이 먼저 공개된 지급기준일은 금액이 채워지는 날 분배금 소식이 된다")
	void createsDistributionUpdateWhenAmountIsFilledLater() {
		published(KEPT, "가짜 ETF", null);
		staged(KEPT, "가짜 ETF", null, "LISTED");
		publishedDistribution(KEPT, LocalDate.of(2097, 3, 3), null, null);
		stagedDistribution(KEPT, LocalDate.of(2097, 3, 3), "120.00", null);

		publishTarget();

		assertThat(items("DISTRIBUTION")).singleElement()
			.satisfies(item -> assertThat(item).containsEntry("title", "가짜 ETF 분배금 120원"));
	}

	@Test
	@DisplayName("신규 상장 ETF가 4개면 신규 상장 소식이 ETF마다 하나씩 4개 생긴다")
	void createsOneListingUpdatePerEtf() {
		for (int i = 1; i <= 4; i++) {
			String ticker = "90821" + i;
			staged(ticker, "신규 ETF" + i, null, "LISTED");
			jdbc.update("UPDATE etf_staging SET listed_date = ? WHERE ticker = ?", LocalDate.of(2097, 3, 2 + i),
				ticker);
		}

		publishTarget();

		assertThat(items("LISTING")).extracting(item -> item.get("source_key")).containsExactlyInAnyOrder(
			"LISTING:908211:2097-03-06", "LISTING:908212:2097-03-06", "LISTING:908213:2097-03-06",
			"LISTING:908214:2097-03-06");
		assertThat(items("LISTING")).filteredOn(item -> "908211".equals(item.get("etf_ticker"))).singleElement()
			.satisfies(item -> assertThat(item).containsEntry("title", "신규 ETF1 신규 상장")
				.containsEntry("summary", "신규 ETF1이 2097년 3월 3일에 새로 상장했어요."));
	}

	@Test
	@DisplayName("상장폐지 소식은 감지일이 발표일이고, 그 종목을 상장으로 되돌리면 상장폐지 소식이 HIDDEN이 된다")
	void hidesDelistingUpdateWhenRelisted() {
		published(KEPT, "가짜 ETF", null);
		staged(KEPT, "가짜 ETF", null, "DELISTED");
		jdbc.update("UPDATE etf_staging SET delisted_detected_on = ? WHERE ticker = ?", PREVIOUS, KEPT);

		publishTarget();

		assertThat(items("DELISTING")).singleElement().satisfies(item -> {
			assertThat(item).containsEntry("source_key", "DELISTING:" + KEPT + ":2097-03-05")
				.containsEntry("status", "EXPLAINED").containsEntry("summary", "가짜 ETF가 상장폐지됐어요.");
			assertThat(item.get("published_date")).isEqualTo(java.sql.Date.valueOf(PREVIOUS));
		});

		jdbc.update("""
			UPDATE etf_staging SET listing_status = 'LISTED', delisted_detected_on = NULL WHERE ticker = ?
			""", KEPT);
		allSucceeded(NEXT);
		assertThat(service.publish(new BatchRunContext(logService), NEXT))
			.isEqualTo(DailyPublishService.Outcome.PUBLISHED);

		assertThat(items("DELISTING")).singleElement()
			.satisfies(item -> assertThat(item).containsEntry("status", "HIDDEN"));
	}

	@Test
	@DisplayName("공개본이 없던 DB의 첫 공개는 기준본이라 ETF 자체 변화 소식을 하나도 만들지 않는다")
	void createsNoUpdateOnFirstPublish() {
		jdbc.update("DELETE FROM publish_state");
		staged(KEPT, "신규 ETF", null, "LISTED");
		stagedDistribution(KEPT, LocalDate.of(2097, 3, 3), "30.00", null);

		publishTarget();

		assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM update_item WHERE source = 'ETF' AND etf_ticker = ?",
			Integer.class, KEPT)).isZero();
	}

	@Test
	@DisplayName("같은 목표 거래일을 다시 공개하려 해도 소식 수가 늘지 않는다")
	void doesNotDuplicateUpdatesOnRerun() {
		staged(KEPT, "신규 ETF", null, "LISTED");
		publishTarget();

		assertThat(service.publish(new BatchRunContext(logService), TARGET))
			.isEqualTo(DailyPublishService.Outcome.ALREADY_PUBLISHED);

		assertThat(items("LISTING")).hasSize(1);
	}

	private void publishTarget() {
		allSucceeded(TARGET);
		assertThat(service.publish(new BatchRunContext(logService), TARGET))
			.isEqualTo(DailyPublishService.Outcome.PUBLISHED);
	}

	/** 908201~908299 종목의 그 유형 ETF 소식과 템플릿 해설 한줄요약 */
	private List<Map<String, Object>> items(String type) {
		return jdbc.queryForList("""
			SELECT i.source_key, i.etf_ticker, i.title, i.target_kind, i.status, i.source_url, i.published_date,
				e.generator, JSON_UNQUOTE(JSON_EXTRACT(e.content, '$.summary')) AS summary
			FROM update_item i LEFT JOIN update_explanation e ON e.update_item_id = i.id
			WHERE i.source = 'ETF' AND i.update_type = ? AND i.etf_ticker BETWEEN '908200' AND '908299'
			ORDER BY i.id
			""", type);
	}

	private void allSucceeded(LocalDate baseDate) {
		for (BatchJob job : DailyPublishService.REQUIRED_JOBS) {
			jdbc.update("""
				INSERT INTO batch_run_log (job_name, base_date, status, retry_count, started_at, heartbeat_at,
					finished_at)
				VALUES (?, ?, 'SUCCESS', 0, ?, ?, ?)
				""", job.name(), baseDate, UPDATED, UPDATED, UPDATED);
		}
	}

	private void publishState(LocalDate baseDate) {
		jdbc.update("""
			INSERT INTO publish_state (id, published_base_date, published_at) VALUES (1, ?, ?) AS s
			ON DUPLICATE KEY UPDATE published_base_date = s.published_base_date, published_at = s.published_at
			""", baseDate, CREATED);
	}

	private void published(String ticker, String name, String indexName) {
		jdbc.update("""
			INSERT INTO etf (ticker, name, index_name_krx, listing_status, created_at, updated_at)
			VALUES (?, ?, ?, 'LISTED', ?, ?)
			""", ticker, name, indexName, CREATED, CREATED);
	}

	private void staged(String ticker, String name, String indexName, String listingStatus) {
		jdbc.update("""
			INSERT INTO etf_staging (ticker, name, index_name_krx, listing_status, created_at, updated_at)
			VALUES (?, ?, ?, ?, ?, ?)
			""", ticker, name, indexName, listingStatus, UPDATED, UPDATED);
	}

	private void publishedFee(String ticker, String totalFee, String ter) {
		jdbc.update("INSERT INTO etf_fee (ticker, total_fee, ter, as_of) VALUES (?, ?, ?, ?)", ticker,
			new BigDecimal(totalFee), ter == null ? null : new BigDecimal(ter), PREVIOUS);
	}

	private void stagedFee(String ticker, String totalFee, String ter) {
		jdbc.update("INSERT INTO etf_fee_staging (ticker, total_fee, ter, as_of) VALUES (?, ?, ?, ?)", ticker,
			new BigDecimal(totalFee), ter == null ? null : new BigDecimal(ter), TARGET);
	}

	private void publishedDistribution(String ticker, LocalDate recordDate, String amount, LocalDate payDate) {
		jdbc.update("""
			INSERT INTO etf_distribution (ticker, record_date, pay_date, amount_per_share, updated_at)
			VALUES (?, ?, ?, ?, ?)
			""", ticker, recordDate, payDate, amount == null ? null : new BigDecimal(amount), CREATED);
	}

	private void stagedDistribution(String ticker, LocalDate recordDate, String amount, LocalDate payDate) {
		jdbc.update("""
			INSERT INTO etf_distribution_staging (ticker, record_date, pay_date, amount_per_share, updated_at)
			VALUES (?, ?, ?, ?, ?)
			""", ticker, recordDate, payDate, new BigDecimal(amount), UPDATED);
	}
}
