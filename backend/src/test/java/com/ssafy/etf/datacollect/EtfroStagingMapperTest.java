package com.ssafy.etf.datacollect;

import static org.assertj.core.api.Assertions.*;

import java.time.LocalDate;
import java.time.LocalDateTime;

import javax.sql.DataSource;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

import com.ssafy.etf.support.DbTest;

/**
 * ETFro 수집 대상을 고른다 (Issue #216, data-pipeline.md ETFro 종목 실패·수집 이력). 종목코드는 가짜 값이다.
 */
@DbTest
class EtfroStagingMapperTest {

	private static final LocalDate TARGET_DATE = LocalDate.of(2026, 12, 11);
	private static final LocalDate PREVIOUS_DATE = LocalDate.of(2026, 12, 10);

	@Autowired
	private EtfroStagingMapper mapper;
	@Autowired
	private DataSource dataSource;

	private JdbcTemplate jdbc;

	@BeforeEach
	void setUp() {
		jdbc = new JdbcTemplate(dataSource);
	}

	@Test
	@DisplayName("상장폐지 종목은 ETFro 대상에서 빠진다")
	void countsListedTickersOnly() {
		insertStaging("900001", "LISTED", null);
		insertStaging("900002", "DELISTED", null);

		assertThat(mapper.countTargets()).isEqualTo(1);
		assertThat(mapper.findTickersToCall(TARGET_DATE)).containsExactly("900001");
	}

	@Test
	@DisplayName("목표 거래일에 이미 저장한 종목과 ④ 종목은 빼고, 미호출·①·② 종목과 전날만 저장한 종목은 호출한다")
	void picksTickersNotSavedAndNotValidationFailed() {
		insertStaging("900001", "LISTED", TARGET_DATE);
		insertStaging("900002", "LISTED", PREVIOUS_DATE);
		insertStaging("900003", "LISTED", null);
		insertStaging("900004", "LISTED", null);
		insertStaging("900005", "LISTED", null);
		insertStaging("900006", "LISTED", null);
		insertFailed("900004", TARGET_DATE, BatchErrorType.VALIDATION);
		insertFailed("900005", TARGET_DATE, BatchErrorType.TRANSIENT_CALL);
		insertFailed("900006", PREVIOUS_DATE, BatchErrorType.VALIDATION);

		assertThat(mapper.findTickersToCall(TARGET_DATE)).containsExactly("900002", "900003", "900005", "900006");
	}

	private void insertStaging(String ticker, String status, LocalDate lastSuccess) {
		LocalDateTime createdAt = LocalDateTime.of(2026, 1, 1, 0, 0);
		jdbc.update("INSERT INTO etf_staging (ticker, name, listing_status, etfro_last_success_date, created_at, "
			+ "updated_at) VALUES (?, '가짜 ETF', ?, ?, ?, ?)", ticker, status, lastSuccess, createdAt, createdAt);
	}

	private void insertFailed(String ticker, LocalDate baseDate, BatchErrorType type) {
		jdbc.update(
			"INSERT INTO batch_failed_item (job_name, base_date, ticker, error_type, error_message, created_at) "
				+ "VALUES ('ETFRO_DAILY', ?, ?, ?, '가짜 사유', ?)",
			baseDate, ticker, type.name(),
			LocalDateTime.of(2026, 1, 1, 0, 0));
	}
}
