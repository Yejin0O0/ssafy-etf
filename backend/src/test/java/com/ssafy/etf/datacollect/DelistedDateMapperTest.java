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
 * 상장폐지일을 찾을 종목을 고르고 기록한다 (Issue #258, data-pipeline.md 신규 상장·상장폐지). 종목코드와 날짜는 가짜 값이다.
 */
@DbTest
class DelistedDateMapperTest {

	private static final LocalDate DETECTED_SINCE = LocalDate.of(2097, 1, 1);
	private static final LocalDate DELISTED_ON = LocalDate.of(2097, 3, 5);
	private static final LocalDateTime NOW = LocalDateTime.of(2097, 3, 9, 0, 0);

	@Autowired
	private DelistedDateMapper mapper;
	@Autowired
	private DataSource dataSource;

	private JdbcTemplate jdbc;

	@BeforeEach
	void setUp() {
		jdbc = new JdbcTemplate(dataSource);
	}

	@Test
	@DisplayName("상장폐지이고 폐지일이 빈 종목만 고르고, 폐지일을 이미 기록한 종목과 상장 종목은 고르지 않는다")
	void picksDelistedTickersWithoutDelistedOn() {
		insertStaging("900001", "DELISTED", DETECTED_SINCE, null);
		insertStaging("900002", "DELISTED", DETECTED_SINCE, DELISTED_ON);
		insertStaging("900003", "LISTED", null, null);

		assertThat(mapper.findTickersToLookUp(DETECTED_SINCE)).containsExactly("900001");
	}

	@Test
	@DisplayName("감지일이 재시도 시작일보다 이르면 고르지 않는다")
	void excludesDetectedBeforeRetryWindow() {
		insertStaging("900001", "DELISTED", DETECTED_SINCE.minusDays(1), null);
		insertStaging("900002", "DELISTED", DETECTED_SINCE, null);
		insertStaging("900003", "DELISTED", DETECTED_SINCE.plusDays(1), null);

		assertThat(mapper.findTickersToLookUp(DETECTED_SINCE)).containsExactly("900002", "900003");
	}

	@Test
	@DisplayName("폐지일은 상장폐지이고 폐지일이 빈 종목에만 기록한다")
	void recordsOnlyDelistedRowWithoutDelistedOn() {
		insertStaging("900001", "DELISTED", DETECTED_SINCE, null);
		insertStaging("900002", "LISTED", null, null);
		insertStaging("900003", "DELISTED", DETECTED_SINCE, DELISTED_ON.minusDays(1));

		assertThat(mapper.recordDelistedOn("900001", DELISTED_ON, NOW)).isEqualTo(1);
		assertThat(mapper.recordDelistedOn("900002", DELISTED_ON, NOW)).isZero();
		assertThat(mapper.recordDelistedOn("900003", DELISTED_ON, NOW)).isZero();

		assertThat(delistedOn("900001")).isEqualTo(DELISTED_ON);
		assertThat(delistedOn("900002")).isNull();
		assertThat(delistedOn("900003")).isEqualTo(DELISTED_ON.minusDays(1));
		assertThat(jdbc.queryForObject("SELECT updated_at FROM etf_staging WHERE ticker = '900001'",
			LocalDateTime.class)).isEqualTo(NOW);
	}

	private void insertStaging(String ticker, String status, LocalDate detectedOn, LocalDate delistedOn) {
		LocalDateTime createdAt = LocalDateTime.of(2097, 1, 1, 0, 0);
		jdbc.update("INSERT INTO etf_staging (ticker, name, listing_status, delisted_detected_on, delisted_on, "
			+ "created_at, updated_at) VALUES (?, '가짜 ETF', ?, ?, ?, ?, ?)", ticker, status, detectedOn, delistedOn,
			createdAt, createdAt);
	}

	private LocalDate delistedOn(String ticker) {
		return jdbc.queryForObject("SELECT delisted_on FROM etf_staging WHERE ticker = ?", LocalDate.class, ticker);
	}
}
