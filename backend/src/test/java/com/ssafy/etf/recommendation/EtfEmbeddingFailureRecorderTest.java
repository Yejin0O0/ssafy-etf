package com.ssafy.etf.recommendation;

import static org.assertj.core.api.Assertions.*;

import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import javax.sql.DataSource;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import com.ssafy.etf.datacollect.BatchErrorType;
import com.ssafy.etf.support.DbTest;

/** 임베딩 작업의 실패 행 기록을 실제 DB로 확인한다 (data-pipeline.md 수집 이력, Issue #268). 종목코드는 가짜 값이다. */
@DbTest
@Import(EtfEmbeddingFailureRecorder.class)
class EtfEmbeddingFailureRecorderTest {
	private static final Timestamp NOW = Timestamp.from(Instant.parse("2026-12-08T00:00:00Z"));
	private static final LocalDateTime NOW_LDT = LocalDateTime.of(2026, 12, 8, 0, 0);
	private static final LocalDate DAY0 = LocalDate.of(2026, 12, 1);
	private static final LocalDate DAY1 = LocalDate.of(2026, 12, 2);
	private static final LocalDate DAY2 = LocalDate.of(2026, 12, 3);

	@Autowired
	private EtfEmbeddingFailureRecorder recorder;
	@Autowired
	private DataSource dataSource;

	private JdbcTemplate jdbc;

	@BeforeEach
	void setUp() {
		jdbc = new JdbcTemplate(dataSource);
	}

	@Test
	@DisplayName("재시도 가능한 실패 행을 기록하면 그 종목의 다른 기준일 ①·② 행은 지우고 최신 기준일 하나만 남긴다")
	void retryableRowKeepsOnlyLatestBaseDate() {
		failedItem("T90001", DAY0, "TRANSIENT_CALL");
		failedItem("T90001", DAY1, "NOT_REFLECTED");
		failedItem("T90001", DAY1.minusDays(10), "VALIDATION");
		failedItem("T90002", DAY1, "NOT_REFLECTED");

		recorder.recordRetryable(DAY2, "T90001", BatchErrorType.NOT_REFLECTED, "입력 누락", NOW_LDT);

		assertThat(failedRows("T90001")).containsExactly(DAY1.minusDays(10) + " VALIDATION", DAY2 + " NOT_REFLECTED");
		assertThat(failedRows("T90002")).containsExactly(DAY1 + " NOT_REFLECTED");
	}

	@Test
	@DisplayName("같은 기준일에 다시 실패하면 유형·사유만 바꾸고 처음 실패한 시각을 유지한다")
	void keepsFirstFailureTimeOnSameBaseDate() {
		failedItem("T90001", DAY2, "TRANSIENT_CALL");
		failedItem("T90002", DAY2, "VALIDATION");
		LocalDateTime first = createdAt("T90001");

		recorder.recordRetryable(DAY2, "T90001", BatchErrorType.NOT_REFLECTED, "입력 누락", NOW_LDT.plusDays(1));
		recorder.recordGenerationImpossible(DAY2, "T90002", "생성 불가: 사유", NOW_LDT.plusDays(1));

		assertThat(failedRows("T90001")).containsExactly(DAY2 + " NOT_REFLECTED");
		assertThat(createdAt("T90001")).isEqualTo(first);
		assertThat(failedRows("T90002")).containsExactly(DAY2 + " VALIDATION");
		assertThat(createdAt("T90002")).isEqualTo(first);
	}

	@Test
	@DisplayName("생성 불가를 기록하면 그 종목의 ①·② 행을 지우고 ④ 행을 남긴다")
	void recordsGenerationImpossibleAndClearsRetryableRows() {
		failedItem("T90001", DAY0, "TRANSIENT_CALL");

		recorder.recordGenerationImpossible(DAY2, "T90001", "생성 불가: 사유", NOW_LDT);

		assertThat(failedRows("T90001")).containsExactly(DAY2 + " VALIDATION");
		assertThat(jdbc.queryForObject("SELECT error_message FROM batch_failed_item WHERE ticker = 'T90001'",
			String.class)).isEqualTo("생성 불가: 사유");
	}

	@Test
	@Transactional(propagation = Propagation.NOT_SUPPORTED)
	@DisplayName("새 기준일 행을 쓰다 실패하면 이전 기준일 ①·② 행을 지운 것도 되돌린다")
	void keepsPreviousRowWhenNewRowFails() {
		try {
			failedItem("T90001", DAY0, "TRANSIENT_CALL");

			// error_type은 NOT NULL이라 새 행 쓰기가 DB 오류로 끝난다
			assertThatThrownBy(() -> recorder.recordRetryable(DAY2, "T90001", null, "사유", NOW_LDT))
				.isInstanceOf(RuntimeException.class);

			assertThat(failedRows("T90001")).containsExactly(DAY0 + " TRANSIENT_CALL");
		} finally {
			jdbc.update("DELETE FROM batch_failed_item WHERE job_name = 'EMBEDDING' AND ticker = 'T90001'");
		}
	}

	@Test
	@Transactional(propagation = Propagation.NOT_SUPPORTED)
	@DisplayName("생성 불가 행을 쓰다 실패하면 이전 기준일 ①·② 행을 지운 것도 되돌린다")
	void keepsPreviousRowWhenGenerationImpossibleFails() {
		try {
			failedItem("T90001", DAY0, "NOT_REFLECTED");

			// error_message는 1000자까지라 새 행 쓰기가 DB 오류로 끝난다
			assertThatThrownBy(() -> recorder.recordGenerationImpossible(DAY2, "T90001", "가".repeat(1001), NOW_LDT))
				.isInstanceOf(RuntimeException.class);

			assertThat(failedRows("T90001")).containsExactly(DAY0 + " NOT_REFLECTED");
		} finally {
			jdbc.update("DELETE FROM batch_failed_item WHERE job_name = 'EMBEDDING' AND ticker = 'T90001'");
		}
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
}
