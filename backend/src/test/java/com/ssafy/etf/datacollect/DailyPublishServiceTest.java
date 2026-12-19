package com.ssafy.etf.datacollect;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import java.math.BigDecimal;
import java.sql.Date;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

import javax.sql.DataSource;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mybatis.spring.SqlSessionTemplate;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import com.ssafy.etf.etf.EtfListMapper;
import com.ssafy.etf.etf.EtfListRow;
import com.ssafy.etf.etf.EtfListSort;
import com.ssafy.etf.etf.EtfSearchMatch;
import com.ssafy.etf.etf.SearchMatchType;
import com.ssafy.etf.support.DbTest;
import com.ssafy.etf.support.MutableClock;
import com.ssafy.etf.updates.EtfChangeUpdateService;
import com.ssafy.etf.updates.TemplateUpdateWriter;

/**
 * 공개본 전환 (Issue #231, ADR 0030, MVP-L01·D07). 같은 목표 거래일의 KRX·ETFro·위험 수준 계산이 모두 성공하면 준비 테이블을 한 트랜잭션으로
 * 공개 테이블에 옮기고 공개 기준일을 바꾼다. 종목코드(908xxx)·이름·수치·기준일(2097년)은 가짜 값이다.
 */
@DbTest
@Import({DailyPublishService.class, DailyPublishWriter.class, ClosingPriceSnapshotService.class,
	BatchRunLogService.class, EtfChangeUpdateService.class, TemplateUpdateWriter.class,
	DailyPublishServiceTest.Config.class})
class DailyPublishServiceTest {

	private static final LocalDate TARGET = LocalDate.of(2097, 3, 6);
	private static final LocalDate PREVIOUS = LocalDate.of(2097, 3, 5);
	private static final LocalDate OLDER = LocalDate.of(2097, 3, 4);
	private static final LocalDateTime CREATED = LocalDateTime.of(2097, 1, 2, 0, 0);
	private static final LocalDateTime UPDATED = LocalDateTime.of(2097, 3, 6, 23, 0);

	private static final String KEPT = "908001";
	private static final String ADDED = "908002";
	private static final String DELISTED = "908003";
	private static final String SAME_FEE = "908004";
	private static final String AS_OF_ONLY = "908005";

	@Autowired
	private DailyPublishService service;
	@MockitoSpyBean
	private BatchRunLogService logService;
	@Autowired
	private EtfListMapper listMapper;
	@Autowired
	private DataSource dataSource;
	@Autowired
	private SqlSessionTemplate sqlSession;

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
	}

	@ParameterizedTest
	@EnumSource(value = BatchJob.class, names = {"KRX_DAILY", "ETFRO_DAILY", "RISK_CALC"})
	@DisplayName("세 작업 중 하나라도 성공하지 않았으면 공개하지 않고 공개 기준일과 공개 테이블이 그대로다")
	void doesNotPublishUnlessAllThreeJobsSucceeded(BatchJob notSucceeded) {
		publishedKeptEtf(PREVIOUS);
		stagedKeptEtf("새 이름");
		for (BatchJob job : List.of(BatchJob.KRX_DAILY, BatchJob.ETFRO_DAILY, BatchJob.RISK_CALC)) {
			if (job == notSucceeded) {
				history(job, TARGET, BatchStatus.PARTIAL);
			} else {
				history(job, TARGET, BatchStatus.SUCCESS);
			}
		}

		assertThat(publish()).isEqualTo(DailyPublishService.Outcome.NOT_READY);

		assertThat(publishedBaseDate()).isEqualTo(PREVIOUS);
		assertThat(publishedName(KEPT)).isEqualTo("이전 이름");
		assertThat(historyStatus(BatchJob.DAILY_PUBLISH, TARGET)).isNull();
	}

	@Test
	@DisplayName("작업 이력이 없거나 KRX 누락분 채우기만 성공한 목표 거래일은 공개하지 않는다")
	void doesNotPublishWithBackfillSuccessOnly() {
		publishedKeptEtf(PREVIOUS);
		stagedKeptEtf("새 이름");
		history(BatchJob.KRX_BACKFILL, TARGET, BatchStatus.SUCCESS);
		history(BatchJob.ETFRO_DAILY, TARGET, BatchStatus.SUCCESS);

		assertThat(publish()).isEqualTo(DailyPublishService.Outcome.NOT_READY);

		assertThat(publishedBaseDate()).isEqualTo(PREVIOUS);
		assertThat(publishedName(KEPT)).isEqualTo("이전 이름");
	}

	@Test
	@DisplayName("공개가 끝나면 준비 테이블이 공개 테이블에 upsert되고 공개 기준일이 목표 거래일이 되며 DAILY_PUBLISH가 SUCCESS다")
	void publishesStagingAndMovesPublishedBaseDate() {
		publishedKeptEtf(PREVIOUS);
		stagedKeptEtf("새 이름");
		stagedEtf(ADDED, "신규 종목", "LISTED");
		price(KEPT, TARGET, 12_000L);
		price(ADDED, TARGET, 5_000L);
		stagedFee(ADDED, "0.300000", null, TARGET);
		stagedDistribution(KEPT, LocalDate.of(2097, 2, 27), "50.00");
		stagedRiskLevel(KEPT, 3);
		stagedRiskLevel(ADDED, 5);
		allSucceeded(TARGET);

		assertThat(publish()).isEqualTo(DailyPublishService.Outcome.PUBLISHED);

		assertThat(publishedBaseDate()).isEqualTo(TARGET);
		assertThat(historyStatus(BatchJob.DAILY_PUBLISH, TARGET)).isEqualTo("SUCCESS");
		assertThat(publishedName(KEPT)).isEqualTo("새 이름");
		assertThat(publishedName(ADDED)).isEqualTo("신규 종목");
		assertThat(jdbc.queryForObject("SELECT created_at FROM etf WHERE ticker = ?", LocalDateTime.class, KEPT))
			.isEqualTo(CREATED);
		assertThat(jdbc.queryForMap("SELECT price_base_date, close_price, is_stale FROM etf_current_price "
			+ "WHERE ticker = ?", KEPT))
			.containsEntry("price_base_date", Date.valueOf(TARGET))
			.containsEntry("close_price", 12_000L)
			.containsEntry("is_stale", false);
		assertThat(jdbc.queryForObject("SELECT total_fee FROM etf_fee WHERE ticker = ?", BigDecimal.class, ADDED))
			.isEqualByComparingTo("0.3");
		assertThat(jdbc.queryForObject("SELECT amount_per_share FROM etf_distribution WHERE ticker = ? "
			+ "AND record_date = ?", BigDecimal.class, KEPT, LocalDate.of(2097, 2, 27))).isEqualByComparingTo("50");
		assertThat(jdbc.queryForObject("SELECT risk_level FROM etf_risk_level WHERE ticker = ?", Integer.class, KEPT))
			.isEqualTo(3);
		assertThat(jdbc.queryForObject("SELECT risk_level FROM etf_risk_level WHERE ticker = ?", Integer.class,
			ADDED)).isEqualTo(5);
	}

	@Test
	@DisplayName("위험 수준의 계산 기간(가장 오래된·가장 최근 주간 종가 날짜)도 공개 테이블로 옮겨진다(risk-level.md 1-4)")
	void publishesRiskCalcPeriod() {
		publishedKeptEtf(PREVIOUS);
		stagedKeptEtf("새 이름");
		price(KEPT, TARGET, 12_000L);
		stagedRiskLevel(KEPT, 2);
		jdbc.update("UPDATE etf_risk_level_staging SET calc_period_start = ?, calc_period_end = ? WHERE ticker = ?",
			TARGET.minusDays(7L * 99), TARGET, KEPT);
		allSucceeded(TARGET);

		assertThat(publish()).isEqualTo(DailyPublishService.Outcome.PUBLISHED);

		assertThat(jdbc.queryForMap("SELECT calc_period_start, calc_period_end FROM etf_risk_level WHERE ticker = ?",
			KEPT))
			.containsEntry("calc_period_start", Date.valueOf(TARGET.minusDays(7L * 99)))
			.containsEntry("calc_period_end", Date.valueOf(TARGET));
	}

	@Test
	@DisplayName("구성 공개 범위(전체 구성종목 수·공개 범위)와 분배율도 공개 테이블로 옮겨진다 (Issue #250)")
	void publishesDisclosureAndDistributionRate() {
		publishedKeptEtf(PREVIOUS);
		jdbc.update("UPDATE etf SET holdings_count = 10, holdings_disclosure_policy = 'all', distribution_rate = 2.5"
			+ " WHERE ticker = ?", KEPT);
		stagedKeptEtf("새 이름");
		jdbc.update("UPDATE etf_staging SET holdings_count = 30, holdings_disclosure_policy = 'top10',"
			+ " distribution_rate = NULL WHERE ticker = ?", KEPT);
		allSucceeded(TARGET);

		assertThat(publish()).isEqualTo(DailyPublishService.Outcome.PUBLISHED);

		assertThat(jdbc.queryForMap(
			"SELECT holdings_count, holdings_disclosure_policy, distribution_rate FROM etf WHERE ticker = ?", KEPT))
			.containsEntry("holdings_count", 30)
			.containsEntry("holdings_disclosure_policy", "top10")
			.containsEntry("distribution_rate", null);
	}

	@Test
	@DisplayName("구성종목은 종목마다 준비 테이블 행으로 통째로 바뀌고 줄어든 순위는 지워진다")
	void replacesHoldingsPerTicker() {
		publishedKeptEtf(PREVIOUS);
		publishedHolding(KEPT, 1, "옛 구성종목1");
		publishedHolding(KEPT, 2, "옛 구성종목2");
		publishedHolding(KEPT, 3, "옛 구성종목3");
		stagedKeptEtf("이전 이름");
		stagedHolding(KEPT, 1, "새 구성종목1");
		stagedHolding(KEPT, 2, "새 구성종목2");
		allSucceeded(TARGET);

		assertThat(publish()).isEqualTo(DailyPublishService.Outcome.PUBLISHED);

		assertThat(holdingNames(KEPT)).containsExactly("새 구성종목1", "새 구성종목2");
	}

	@Test
	@DisplayName("구성종목을 빈 응답으로 받은 종목은 공개 뒤 이전 구성종목이 남지 않는다")
	void removesPreviousHoldingsWhenHoldingsCameEmpty() {
		publishedKeptEtf(PREVIOUS);
		publishedHolding(KEPT, 1, "옛 구성종목1");
		publishedHolding(KEPT, 2, "옛 구성종목2");
		stagedKeptEtf("이전 이름");
		allSucceeded(TARGET);

		assertThat(publish()).isEqualTo(DailyPublishService.Outcome.PUBLISHED);

		assertThat(holdingNames(KEPT)).isEmpty();
	}

	@Test
	@DisplayName("ETFro 수집에 실패한 종목은 준비 테이블에 남은 마지막 성공 값(보수·구성 기준일·구성 공개 범위·분배율·구성종목)이 함께 공개된다")
	void publishesLastSuccessfulEtfroValuesForFailedTicker() {
		LocalDate lastSuccess = LocalDate.of(2097, 3, 3);
		publishedKeptEtf(OLDER);
		publishedFee(KEPT, "0.500000", null, LocalDate.of(2097, 2, 1));
		publishedHolding(KEPT, 1, "더 옛 구성종목");
		stagedKeptEtf("이전 이름");
		jdbc.update("UPDATE etf_staging SET holdings_as_of = ?, etfro_last_success_date = ?, holdings_count = 30,"
			+ " holdings_disclosure_policy = 'all', distribution_rate = 0 WHERE ticker = ?", lastSuccess, lastSuccess,
			KEPT);
		stagedFee(KEPT, "0.400000", null, lastSuccess);
		stagedHolding(KEPT, 1, "마지막 성공 구성종목");
		allSucceeded(TARGET);
		jdbc.update("""
			INSERT INTO batch_failed_item (job_name, base_date, ticker, error_type, error_message, created_at)
			VALUES ('ETFRO_DAILY', ?, ?, 'TRANSIENT_CALL', '가짜 호출 실패', ?)
			""", TARGET, KEPT, UPDATED);

		assertThat(publish()).isEqualTo(DailyPublishService.Outcome.PUBLISHED);

		assertThat(jdbc.queryForMap("SELECT total_fee, as_of FROM etf_fee WHERE ticker = ?", KEPT))
			.containsEntry("as_of", Date.valueOf(lastSuccess));
		assertThat(jdbc.queryForMap("SELECT holdings_as_of, etfro_last_success_date FROM etf WHERE ticker = ?",
			KEPT))
			.containsEntry("holdings_as_of", Date.valueOf(lastSuccess))
			.containsEntry("etfro_last_success_date", Date.valueOf(lastSuccess));
		Map<String, Object> disclosure = jdbc.queryForMap(
			"SELECT holdings_count, holdings_disclosure_policy, distribution_rate FROM etf WHERE ticker = ?", KEPT);
		assertThat(disclosure).containsEntry("holdings_count", 30).containsEntry("holdings_disclosure_policy", "all");
		assertThat((BigDecimal)disclosure.get("distribution_rate")).isEqualByComparingTo("0");
		assertThat(holdingNames(KEPT)).containsExactly("마지막 성공 구성종목");
	}

	@Test
	@DisplayName("보수가 바뀐 종목만 etf_fee_change에 한 건씩 남고, 공개 테이블에 보수가 없던 종목은 이전 값 없이 남는다")
	void recordsFeeChangeOnlyForChangedTickers() {
		publishedKeptEtf(PREVIOUS);
		publishedEtf(SAME_FEE, "LISTED");
		publishedEtf(AS_OF_ONLY, "LISTED");
		publishedFee(KEPT, "0.500000", "{\"운용보수\": 0.4}", PREVIOUS);
		publishedFee(SAME_FEE, "0.200000", "{\"운용보수\": 0.1}", PREVIOUS);
		publishedFee(AS_OF_ONLY, "0.300000", null, OLDER);
		stagedKeptEtf("이전 이름");
		stagedEtf(SAME_FEE, "같은 보수", "LISTED");
		stagedEtf(AS_OF_ONLY, "기준일만", "LISTED");
		stagedEtf(ADDED, "신규 종목", "LISTED");
		stagedFee(KEPT, "0.450000", "{\"운용보수\": 0.35}", TARGET);
		stagedFee(SAME_FEE, "0.200000", "{\"운용보수\": 0.1}", TARGET);
		stagedFee(AS_OF_ONLY, "0.300000", null, TARGET);
		stagedFee(ADDED, "0.100000", null, TARGET);
		allSucceeded(TARGET);

		assertThat(publish()).isEqualTo(DailyPublishService.Outcome.PUBLISHED);

		List<Map<String, Object>> changes = jdbc.queryForList("""
			SELECT ticker, base_date, JSON_EXTRACT(before_value, '$.total_fee') AS before_fee,
				JSON_EXTRACT(after_value, '$.total_fee') AS after_fee, before_value
			FROM etf_fee_change WHERE ticker BETWEEN '908000' AND '908999' ORDER BY ticker
			""");
		assertThat(changes).extracting(row -> row.get("ticker")).containsExactly(KEPT, ADDED);
		assertThat(changes.getFirst()).containsEntry("base_date", Date.valueOf(TARGET));
		assertThat(new BigDecimal(changes.getFirst().get("before_fee").toString())).isEqualByComparingTo("0.5");
		assertThat(new BigDecimal(changes.getFirst().get("after_fee").toString())).isEqualByComparingTo("0.45");
		assertThat(changes.get(1).get("before_value")).isNull();
		assertThat(jdbc.queryForObject("SELECT as_of FROM etf_fee WHERE ticker = ?", LocalDate.class, AS_OF_ONLY))
			.isEqualTo(TARGET);
	}

	@Test
	@DisplayName("준비 테이블에 없는 상장폐지 종목과 지난 분배금 행은 공개 뒤에도 남는다")
	void keepsDelistedEtfAndPastDistributions() {
		publishedKeptEtf(PREVIOUS);
		publishedEtf(DELISTED, "DELISTED");
		publishedDistribution(KEPT, LocalDate.of(2096, 12, 28), "40.00");
		stagedKeptEtf("이전 이름");
		stagedDistribution(KEPT, LocalDate.of(2097, 2, 27), "50.00");
		allSucceeded(TARGET);

		assertThat(publish()).isEqualTo(DailyPublishService.Outcome.PUBLISHED);

		assertThat(jdbc.queryForObject("SELECT listing_status FROM etf WHERE ticker = ?", String.class, DELISTED))
			.isEqualTo("DELISTED");
		assertThat(jdbc.queryForList("SELECT record_date FROM etf_distribution WHERE ticker = ? ORDER BY record_date",
			LocalDate.class, KEPT)).containsExactly(LocalDate.of(2096, 12, 28), LocalDate.of(2097, 2, 27));
	}

	@Test
	@DisplayName("공개 전에는 사용자 목록 조회가 새 기준일의 시세 행과 준비 테이블 값을 읽지 않고, 공개 뒤에 읽는다")
	void userListReadsNewValuesOnlyAfterPublish() {
		publishedKeptEtf(PREVIOUS);
		jdbc.update("""
			INSERT INTO etf_current_price (ticker, price_base_date, close_price, change_rate, trade_value, net_assets,
				is_stale)
			VALUES (?, ?, 10000, 1.000000, 100, 1000, FALSE)
			""", KEPT, PREVIOUS);
		publishedFee(KEPT, "0.500000", null, PREVIOUS);
		stagedKeptEtf("새 이름");
		stagedFee(KEPT, "0.450000", null, TARGET);
		price(KEPT, TARGET, 12_000L);
		history(BatchJob.KRX_DAILY, TARGET, BatchStatus.SUCCESS);
		history(BatchJob.ETFRO_DAILY, TARGET, BatchStatus.SUCCESS);

		assertThat(publish()).isEqualTo(DailyPublishService.Outcome.NOT_READY);

		EtfListRow before = listRow(KEPT);
		assertThat(before.getName()).isEqualTo("이전 이름");
		assertThat(before.getClosePrice()).isEqualTo(10_000L);
		assertThat(before.getTotalFee()).isEqualByComparingTo("0.5");
		assertThat(listMapper.findPublishedBaseDate()).isEqualTo(PREVIOUS);

		history(BatchJob.RISK_CALC, TARGET, BatchStatus.SUCCESS);
		// 테스트 트랜잭션 안에서 JdbcTemplate으로 넣은 행이 앞 조회의 MyBatis 캐시에 가리지 않게 한다
		sqlSession.clearCache();
		assertThat(publish()).isEqualTo(DailyPublishService.Outcome.PUBLISHED);

		EtfListRow after = listRow(KEPT);
		assertThat(after.getName()).isEqualTo("새 이름");
		assertThat(after.getClosePrice()).isEqualTo(12_000L);
		assertThat(after.getTotalFee()).isEqualByComparingTo("0.45");
		assertThat(listMapper.findPublishedBaseDate()).isEqualTo(TARGET);
	}

	@Test
	@DisplayName("이미 DAILY_PUBLISH가 SUCCESS인 목표 거래일은 다시 공개하지 않는다")
	void doesNotPublishAgainWhenAlreadyPublished() {
		publishedKeptEtf(TARGET);
		stagedKeptEtf("새 이름");
		allSucceeded(TARGET);
		history(BatchJob.DAILY_PUBLISH, TARGET, BatchStatus.SUCCESS);

		assertThat(publish()).isEqualTo(DailyPublishService.Outcome.ALREADY_PUBLISHED);

		assertThat(publishedName(KEPT)).isEqualTo("이전 이름");
	}

	@Test
	@DisplayName("목표 거래일이 공개 기준일보다 이르면 공개하지 않는다")
	void doesNotPublishTargetEarlierThanPublishedBaseDate() {
		publishedKeptEtf(TARGET);
		stagedKeptEtf("새 이름");
		allSucceeded(PREVIOUS);

		assertThat(publish(PREVIOUS)).isEqualTo(DailyPublishService.Outcome.OUTDATED);

		assertThat(publishedBaseDate()).isEqualTo(TARGET);
		assertThat(publishedName(KEPT)).isEqualTo("이전 이름");
		assertThat(historyStatus(BatchJob.DAILY_PUBLISH, PREVIOUS)).isNull();
	}

	@Test
	@Transactional(propagation = Propagation.NOT_SUPPORTED)
	@DisplayName("공개 트랜잭션 중간에 오류가 나면 공개 테이블·공개 기준일·ETF 소식·기본 정보 변경 이력·ETF 출처 상태가 하나도 바뀌지 않고 "
		+ "DAILY_PUBLISH는 FAILED로 남는다")
	void rollsBackEverythingWhenPublishFails() {
		Map<String, Object> publishState = currentPublishState();
		Map<String, Object> etfSourceState = currentEtfSourceState();
		try {
			publishedKeptEtf(PREVIOUS);
			publishedHolding(KEPT, 1, "옛 구성종목1");
			publishedFee(KEPT, "0.500000", null, PREVIOUS);
			stagedKeptEtf("새 이름");
			stagedFee(KEPT, "0.450000", null, TARGET);
			stagedRiskLevel(KEPT, 2);
			price(KEPT, TARGET, 12_000L);
			allSucceeded(TARGET);
			// 공개 테이블과 공개 기준일을 모두 쓴 뒤, 같은 트랜잭션의 SUCCESS 기록에서 실패시킨다
			doThrow(new IllegalStateException("가짜 공개 오류")).doCallRealMethod()
				.when(logService).finish(any(), any());

			assertThat(publish()).isEqualTo(DailyPublishService.Outcome.FAILED);

			assertThat(publishedBaseDate()).isEqualTo(PREVIOUS);
			assertThat(publishedName(KEPT)).isEqualTo("이전 이름");
			assertThat(holdingNames(KEPT)).containsExactly("옛 구성종목1");
			assertThat(jdbc.queryForObject("SELECT total_fee FROM etf_fee WHERE ticker = ?", BigDecimal.class, KEPT))
				.isEqualByComparingTo("0.5");
			assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM etf_current_price WHERE ticker = ?", Integer.class,
				KEPT)).isZero();
			assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM etf_risk_level WHERE ticker = ?", Integer.class,
				KEPT)).isZero();
			assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM etf_fee_change WHERE ticker = ?", Integer.class,
				KEPT)).isZero();
			assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM update_item WHERE etf_ticker = ?", Integer.class,
				KEPT)).isZero();
			assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM etf_info_change WHERE ticker = ?", Integer.class,
				KEPT)).isZero();
			assertThat(currentEtfSourceState()).isEqualTo(etfSourceState);
			assertThat(historyStatus(BatchJob.DAILY_PUBLISH, TARGET)).isEqualTo("FAILED");
		} finally {
			cleanUp(publishState);
			restoreEtfSourceState(etfSourceState);
		}
	}

	private DailyPublishService.Outcome publish() {
		return publish(TARGET);
	}

	private DailyPublishService.Outcome publish(LocalDate targetBaseDate) {
		return service.publish(new BatchRunContext(logService), targetBaseDate);
	}

	private void allSucceeded(LocalDate baseDate) {
		history(BatchJob.KRX_DAILY, baseDate, BatchStatus.SUCCESS);
		history(BatchJob.ETFRO_DAILY, baseDate, BatchStatus.SUCCESS);
		history(BatchJob.RISK_CALC, baseDate, BatchStatus.SUCCESS);
	}

	private void history(BatchJob job, LocalDate baseDate, BatchStatus status) {
		jdbc.update("""
			INSERT INTO batch_run_log (job_name, base_date, status, retry_count, started_at, heartbeat_at, finished_at)
			VALUES (?, ?, ?, 0, ?, ?, ?)
			""", job.name(), baseDate, status.name(), UPDATED, UPDATED, UPDATED);
	}

	private String historyStatus(BatchJob job, LocalDate baseDate) {
		return jdbc.queryForList("SELECT status FROM batch_run_log WHERE job_name = ? AND base_date = ?",
			String.class, job.name(), baseDate).stream().findFirst().orElse(null);
	}

	/** 공개 테이블에 KEPT 종목을 '이전 이름'으로 두고 공개 기준일을 정한다 */
	private void publishedKeptEtf(LocalDate publishedBaseDate) {
		jdbc.update("""
			INSERT INTO etf (ticker, name, listing_status, created_at, updated_at)
			VALUES (?, '이전 이름', 'LISTED', ?, ?)
			""", KEPT, CREATED, CREATED);
		jdbc.update("""
			INSERT INTO publish_state (id, published_base_date, published_at) VALUES (1, ?, ?) AS s
			ON DUPLICATE KEY UPDATE published_base_date = s.published_base_date, published_at = s.published_at
			""", publishedBaseDate, CREATED);
	}

	private void publishedEtf(String ticker, String listingStatus) {
		jdbc.update("""
			INSERT INTO etf (ticker, name, listing_status, created_at, updated_at)
			VALUES (?, '공개 종목', ?, ?, ?)
			""", ticker, listingStatus, CREATED, CREATED);
	}

	private void stagedKeptEtf(String name) {
		jdbc.update("""
			INSERT INTO etf_staging (ticker, name, listing_status, created_at, updated_at)
			VALUES (?, ?, 'LISTED', ?, ?)
			""", KEPT, name, UPDATED, UPDATED);
	}

	private void stagedEtf(String ticker, String name, String listingStatus) {
		jdbc.update("""
			INSERT INTO etf_staging (ticker, name, listing_status, created_at, updated_at)
			VALUES (?, ?, ?, ?, ?)
			""", ticker, name, listingStatus, UPDATED, UPDATED);
	}

	private void price(String ticker, LocalDate baseDate, long closePrice) {
		jdbc.update("""
			INSERT INTO etf_price_daily (ticker, base_date, close_price, change_rate, trade_value, net_assets,
				collected_at)
			VALUES (?, ?, ?, 1.500000, 300, 3000, ?)
			""", ticker, baseDate, closePrice, UPDATED);
	}

	private void publishedFee(String ticker, String totalFee, String components, LocalDate asOf) {
		jdbc.update("INSERT INTO etf_fee (ticker, total_fee, components, as_of) VALUES (?, ?, ?, ?)", ticker,
			new BigDecimal(totalFee), components, asOf);
	}

	private void stagedFee(String ticker, String totalFee, String components, LocalDate asOf) {
		jdbc.update("INSERT INTO etf_fee_staging (ticker, total_fee, components, as_of) VALUES (?, ?, ?, ?)", ticker,
			new BigDecimal(totalFee), components, asOf);
	}

	private void publishedHolding(String ticker, int rank, String name) {
		jdbc.update("""
			INSERT INTO etf_holding (ticker, holding_rank, name, is_cash_or_derivative) VALUES (?, ?, ?, FALSE)
			""", ticker, rank, name);
	}

	private void stagedHolding(String ticker, int rank, String name) {
		jdbc.update("""
			INSERT INTO etf_holding_staging (ticker, holding_rank, name, is_cash_or_derivative)
			VALUES (?, ?, ?, FALSE)
			""", ticker, rank, name);
	}

	private void publishedDistribution(String ticker, LocalDate recordDate, String amount) {
		jdbc.update("""
			INSERT INTO etf_distribution (ticker, record_date, amount_per_share, updated_at) VALUES (?, ?, ?, ?)
			""", ticker, recordDate, new BigDecimal(amount), CREATED);
	}

	private void stagedDistribution(String ticker, LocalDate recordDate, String amount) {
		jdbc.update("""
			INSERT INTO etf_distribution_staging (ticker, record_date, amount_per_share, updated_at)
			VALUES (?, ?, ?, ?)
			""", ticker, recordDate, new BigDecimal(amount), UPDATED);
	}

	private void stagedRiskLevel(String ticker, int riskLevel) {
		jdbc.update("""
			INSERT INTO etf_risk_level_staging (ticker, risk_level, calc_base_date) VALUES (?, ?, ?)
			""", ticker, riskLevel, TARGET);
	}

	private LocalDate publishedBaseDate() {
		return jdbc.queryForObject("SELECT published_base_date FROM publish_state WHERE id = 1", LocalDate.class);
	}

	private String publishedName(String ticker) {
		return jdbc.queryForObject("SELECT name FROM etf WHERE ticker = ?", String.class, ticker);
	}

	private List<String> holdingNames(String ticker) {
		return jdbc.queryForList("SELECT name FROM etf_holding WHERE ticker = ? ORDER BY holding_rank", String.class,
			ticker);
	}

	private EtfListRow listRow(String ticker) {
		List<EtfListRow> rows = listMapper.findPage(EtfListSort.NET_ASSETS_DESC, 0, 10,
			List.of(new EtfSearchMatch(ticker, SearchMatchType.EXACT)));
		assertThat(rows).hasSize(1);
		return rows.getFirst();
	}

	private Map<String, Object> currentPublishState() {
		return jdbc.queryForList("SELECT published_base_date, published_at FROM publish_state WHERE id = 1").stream()
			.findFirst().orElse(null);
	}

	private Map<String, Object> currentEtfSourceState() {
		return jdbc
			.queryForList("SELECT last_success_at, last_success_date FROM update_source_state WHERE source = 'ETF'")
			.stream().findFirst().orElse(null);
	}

	private void restoreEtfSourceState(Map<String, Object> state) {
		if (state == null) {
			jdbc.update("DELETE FROM update_source_state WHERE source = 'ETF'");
		} else {
			jdbc.update(
				"UPDATE update_source_state SET last_success_at = ?, last_success_date = ? WHERE source = 'ETF'",
				state.get("last_success_at"), state.get("last_success_date"));
		}
	}

	/** 커밋하는 테스트가 남긴 가짜 종목 행과 이력을 지우고, 공개 기준일을 테스트 전으로 되돌린다 */
	private void cleanUp(Map<String, Object> publishState) {
		jdbc.update("""
			DELETE e FROM update_explanation e JOIN update_item i ON i.id = e.update_item_id
			WHERE i.etf_ticker BETWEEN '908000' AND '908999'
			""");
		jdbc.update("DELETE FROM update_item WHERE etf_ticker BETWEEN '908000' AND '908999'");
		for (String table : List.of("etf_info_change", "etf_fee_change", "etf_holding", "etf_fee", "etf_current_price",
			"etf_distribution", "etf_risk_level", "etf_holding_staging", "etf_fee_staging",
			"etf_current_price_staging", "etf_distribution_staging", "etf_risk_level_staging", "etf_price_daily",
			"etf", "etf_staging")) {
			jdbc.update("DELETE FROM " + table + " WHERE ticker BETWEEN '908000' AND '908999'");
		}
		jdbc.update("DELETE FROM batch_failed_item WHERE base_date BETWEEN ? AND ?", OLDER, TARGET);
		jdbc.update("DELETE FROM batch_run_log WHERE base_date BETWEEN ? AND ?", OLDER, TARGET);
		if (publishState == null) {
			jdbc.update("DELETE FROM publish_state WHERE id = 1");
		} else {
			jdbc.update("UPDATE publish_state SET published_base_date = ?, published_at = ? WHERE id = 1",
				publishState.get("published_base_date"), publishState.get("published_at"));
		}
	}
}
