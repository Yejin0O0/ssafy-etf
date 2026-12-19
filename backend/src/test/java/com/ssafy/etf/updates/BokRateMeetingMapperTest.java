package com.ssafy.etf.updates;

import static org.assertj.core.api.Assertions.*;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

import com.ssafy.etf.support.DbTest;

/**
 * 금통위 결정회의 일정 SQL (ERD 9절, Issue #350). 날짜(2097년)와 링크는 가짜 값이다.
 */
@DbTest
class BokRateMeetingMapperTest {

	private static final LocalDate FIRST = LocalDate.of(2097, 1, 15);
	private static final LocalDate SECOND = LocalDate.of(2097, 2, 25);
	private static final LocalDateTime CREATED = LocalDateTime.of(2097, 1, 15, 9, 0);
	private static final String URL = "https://www.bok.or.kr/portal/bbs/P0000559/view.do?nttId=1";

	@Autowired
	private BokRateMeetingMapper mapper;
	@Autowired
	private JdbcTemplate jdbc;

	@Test
	@DisplayName("시드를 다시 넣어도 행이 늘지 않고, 사람이 채운 결정문 링크를 빈 시드 값으로 지우지 않는다")
	void upsertKeepsStatementUrl() {
		mapper.upsertAll(List.of(new BokRateMeeting(FIRST, URL), new BokRateMeeting(SECOND, null)));
		mapper.upsertAll(List.of(new BokRateMeeting(FIRST, null), new BokRateMeeting(SECOND, URL)));

		assertThat(mapper.findAll()).filteredOn(meeting -> meeting.meetingDate().getYear() == 2097)
			.containsExactly(new BokRateMeeting(FIRST, URL), new BokRateMeeting(SECOND, URL));
	}

	@Test
	@DisplayName("결정문 링크를 나중에 채우면 이미 만든 기준금리 소식의 원문 링크가 그 링크로 바뀐다")
	void syncsStatementUrlToExistingUpdate() {
		mapper.upsertAll(List.of(new BokRateMeeting(FIRST, null)));
		jdbc.update("""
			INSERT INTO update_item (source, source_key, update_type, title, published_date, source_url, target_kind,
				status, created_at, updated_at)
			VALUES ('BOK', ?, 'BASE_RATE', '가짜 기준금리 소식', ?, ?, 'MARKET', 'EXPLAINED', ?, ?)
			""", FIRST.toString(), FIRST, BokRateTemplate.BASE_RATE_PAGE, CREATED, CREATED);
		mapper.upsertAll(List.of(new BokRateMeeting(FIRST, URL)));

		assertThat(mapper.syncStatementUrls(LocalDateTime.of(2097, 1, 16, 9, 0))).isEqualTo(1);
		assertThat(mapper.syncStatementUrls(LocalDateTime.of(2097, 1, 16, 9, 0))).isZero();
		assertThat(jdbc.queryForObject("SELECT source_url FROM update_item WHERE source = 'BOK' AND source_key = ?",
			String.class, FIRST.toString())).isEqualTo(URL);
	}

	@Test
	@DisplayName("시드에서 뺀 앞으로의 결정일은 지우고, 지난 결정일은 시드에 없어도 남긴다")
	void deletesOnlyFutureMeetingsMissingFromSeed() {
		mapper.upsertAll(List.of(new BokRateMeeting(FIRST, null), new BokRateMeeting(SECOND, null)));

		assertThat(mapper.deleteFutureExcept(FIRST, List.of(new BokRateMeeting(SECOND.plusDays(1), null))))
			.isEqualTo(1);
		assertThat(mapper.deleteFutureExcept(FIRST.minusDays(1), List.of(new BokRateMeeting(FIRST, null)))).isZero();

		assertThat(mapper.findAll()).filteredOn(meeting -> meeting.meetingDate().getYear() == 2097)
			.containsExactly(new BokRateMeeting(FIRST, null));
	}
}
