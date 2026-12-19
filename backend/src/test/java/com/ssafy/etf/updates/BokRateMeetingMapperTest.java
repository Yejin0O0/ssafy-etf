package com.ssafy.etf.updates;

import static org.assertj.core.api.Assertions.*;

import java.time.LocalDate;
import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import com.ssafy.etf.support.DbTest;

/**
 * 금통위 결정회의 일정 SQL (ERD 9절, Issue #350). 날짜(2097년)와 링크는 가짜 값이다.
 */
@DbTest
class BokRateMeetingMapperTest {

	private static final LocalDate FIRST = LocalDate.of(2097, 1, 15);
	private static final LocalDate SECOND = LocalDate.of(2097, 2, 25);
	private static final String URL = "https://www.bok.or.kr/portal/bbs/P0000559/view.do?nttId=1";

	@Autowired
	private BokRateMeetingMapper mapper;

	@Test
	@DisplayName("시드를 다시 넣어도 행이 늘지 않고, 사람이 채운 결정문 링크를 빈 시드 값으로 지우지 않는다")
	void upsertKeepsStatementUrl() {
		mapper.upsertAll(List.of(new BokRateMeeting(FIRST, URL), new BokRateMeeting(SECOND, null)));
		mapper.upsertAll(List.of(new BokRateMeeting(FIRST, null), new BokRateMeeting(SECOND, URL)));

		assertThat(mapper.findAll()).filteredOn(meeting -> meeting.meetingDate().getYear() == 2097)
			.containsExactly(new BokRateMeeting(FIRST, URL), new BokRateMeeting(SECOND, URL));
	}
}
