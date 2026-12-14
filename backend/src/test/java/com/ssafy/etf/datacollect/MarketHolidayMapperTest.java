package com.ssafy.etf.datacollect;

import static org.assertj.core.api.Assertions.*;

import java.time.LocalDate;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

import com.ssafy.etf.support.DbTest;

/**
 * {@code market_holiday} 적재 (Issue #210). 날짜는 가짜다.
 */
@DbTest
class MarketHolidayMapperTest {

	private static final LocalDate FAKE_HOLIDAY = LocalDate.parse("2099-12-21");

	@Autowired
	private MarketHolidayMapper mapper;

	@Autowired
	private JdbcTemplate jdbc;

	@Test
	@DisplayName("같은 휴장일을 다시 넣어도 한 행이고 이름만 바뀐다")
	void upsertTwiceKeepsOneRow() {
		mapper.upsert(new MarketHoliday(FAKE_HOLIDAY, "가짜 휴장일"));
		mapper.upsert(new MarketHoliday(FAKE_HOLIDAY, "이름 바꾼 가짜 휴장일"));

		assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM market_holiday WHERE holiday_date = ?", Integer.class,
			FAKE_HOLIDAY)).isEqualTo(1);
		assertThat(jdbc.queryForObject("SELECT name FROM market_holiday WHERE holiday_date = ?", String.class,
			FAKE_HOLIDAY)).isEqualTo("이름 바꾼 가짜 휴장일");
		assertThat(mapper.findAllDates()).contains(FAKE_HOLIDAY);
	}
}
