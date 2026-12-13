package com.ssafy.etf.datacollect;

import static org.assertj.core.api.Assertions.*;

import java.time.LocalDate;
import java.time.LocalDateTime;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import com.ssafy.etf.support.DbTest;

/**
 * 실패 종목 SQL을 실제 테이블로 확인한다 (data-pipeline.md 수집 이력, Issue #179). 종목코드는 가짜 값이다.
 */
@DbTest
class BatchFailedItemMapperTest {

	private static final LocalDate BASE_DATE = LocalDate.of(2026, 12, 4);
	private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 4, 23, 30);

	@Autowired
	private BatchFailedItemMapper mapper;

	@Test
	@DisplayName("실패 종목을 기록하고, 다시 받아 성공하면 그 행이 지워진다")
	void recordThenDeleteOnSuccess() {
		mapper.upsert(BatchJob.ETFRO_DAILY, BASE_DATE, "900001", BatchErrorType.TRANSIENT_CALL, "타임아웃", NOW);
		mapper.upsert(BatchJob.ETFRO_DAILY, BASE_DATE, "900002", BatchErrorType.NOT_REFLECTED, null, NOW);

		mapper.delete(BatchJob.ETFRO_DAILY, BASE_DATE, "900001");

		assertThat(mapper.findAll(BatchJob.ETFRO_DAILY, BASE_DATE)).containsExactly(
			new BatchFailedItem("900002", BatchErrorType.NOT_REFLECTED, null));
	}

	@Test
	@DisplayName("같은 종목이 다시 실패하면 한 행으로 유지되고 실패 유형·사유가 바뀐다")
	void failingAgainUpdatesSameRow() {
		mapper.upsert(BatchJob.ETFRO_DAILY, BASE_DATE, "900001", BatchErrorType.TRANSIENT_CALL, "타임아웃", NOW);
		mapper.upsert(BatchJob.ETFRO_DAILY, BASE_DATE, "900001", BatchErrorType.VALIDATION, "종목코드 불일치",
			NOW.plusMinutes(1));

		assertThat(mapper.findAll(BatchJob.ETFRO_DAILY, BASE_DATE)).containsExactly(
			new BatchFailedItem("900001", BatchErrorType.VALIDATION, "종목코드 불일치"));
	}

	@Test
	@DisplayName("실패 종목은 작업·기준일별로 따로 모인다")
	void itemsAreScopedByJobAndBaseDate() {
		mapper.upsert(BatchJob.ETFRO_DAILY, BASE_DATE, "900001", BatchErrorType.TRANSIENT_CALL, null, NOW);
		mapper.upsert(BatchJob.EMBEDDING, BASE_DATE, "900001", BatchErrorType.TRANSIENT_CALL, null, NOW);
		mapper.upsert(BatchJob.ETFRO_DAILY, BASE_DATE.plusDays(1), "900001", BatchErrorType.TRANSIENT_CALL, null, NOW);

		mapper.delete(BatchJob.ETFRO_DAILY, BASE_DATE, "900001");

		assertThat(mapper.findAll(BatchJob.ETFRO_DAILY, BASE_DATE)).isEmpty();
		assertThat(mapper.findAll(BatchJob.EMBEDDING, BASE_DATE)).hasSize(1);
		assertThat(mapper.findAll(BatchJob.ETFRO_DAILY, BASE_DATE.plusDays(1))).hasSize(1);
	}
}
