package com.ssafy.etf.datacollect;

import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * 서버 시작 때 휴장일 CSV를 넣는다 (Issue #210). 날짜는 가짜다.
 */
class MarketHolidaySeedLoaderTest {

	private final TradingCalendarService service = mock(TradingCalendarService.class);

	@Test
	@DisplayName("휴장일 CSV가 있으면 읽은 휴장일을 넣는다")
	void savesHolidaysFromSeedFile(
		@TempDir
		Path dir) throws IOException {
		Path file = dir.resolve("market-holiday.csv");
		Files.writeString(file, "holiday_date,name\n2026-12-21,가짜 휴장일\n", StandardCharsets.UTF_8);

		new MarketHolidaySeedLoader(service, file.toString()).run(null);

		verify(service).saveHolidays(List.of(new MarketHoliday(LocalDate.parse("2026-12-21"), "가짜 휴장일")));
	}

	@Test
	@DisplayName("휴장일 CSV가 없으면 아무것도 넣지 않고 서버는 뜬다")
	void skipsWhenSeedFileMissing(
		@TempDir
		Path dir) {
		new MarketHolidaySeedLoader(service, dir.resolve("none.csv").toString()).run(null);

		verify(service, never()).saveHolidays(anyList());
	}
}
