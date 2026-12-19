package com.ssafy.etf.updates;

import static org.assertj.core.api.Assertions.*;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;

/**
 * 금통위 결정회의 일정 시드 (Issue #350).
 */
class BokRateMeetingSeedTest {

	@Test
	@DisplayName("주석·빈 줄을 건너뛰고 결정일과 비어 있을 수 있는 결정문 링크를 읽는다")
	void readsMeetings() {
		List<BokRateMeeting> meetings = read("""
			# 출처
			2097-01-15,

			2097-02-25,https://www.bok.or.kr/portal/bbs/P0000559/view.do?nttId=1
			""");

		assertThat(meetings).containsExactly(new BokRateMeeting(LocalDate.of(2097, 1, 15), null),
			new BokRateMeeting(LocalDate.of(2097, 2, 25), "https://www.bok.or.kr/portal/bbs/P0000559/view.do?nttId=1"));
	}

	@Test
	@DisplayName("형식이 틀린 줄은 줄 번호를 알리고 멈춘다")
	void rejectsInvalidLine() {
		assertThatThrownBy(() -> read("# 주석\n2097/01/15,\n")).isInstanceOf(IllegalStateException.class)
			.hasMessageContaining("2번째 줄");
		assertThatThrownBy(() -> read("2097-01-15\n")).isInstanceOf(IllegalStateException.class)
			.hasMessageContaining("1번째 줄");
	}

	@Test
	@DisplayName("레포의 시드는 올해와 다음 해 결정회의를 해마다 8번씩 결정일 순으로 담는다")
	void bundledSeedHasEightMeetingsPerYear() throws IOException {
		List<BokRateMeeting> meetings;
		try (InputStream input = new ClassPathResource(BokRateMeetingSeedLoader.SEED).getInputStream()) {
			meetings = BokRateMeetingSeed.read(input);
		}

		assertThat(meetings).extracting(BokRateMeeting::meetingDate).isSorted().doesNotHaveDuplicates();
		assertThat(meetings).filteredOn(meeting -> meeting.meetingDate().getYear() == 2026).hasSize(8);
		assertThat(meetings).filteredOn(meeting -> meeting.meetingDate().getYear() == 2027).hasSize(8);
		assertThat(meetings).allSatisfy(meeting -> assertThat(meeting.statementUrl()).isNull());
	}

	private static List<BokRateMeeting> read(String text) {
		return BokRateMeetingSeed.read(new ByteArrayInputStream(text.getBytes(StandardCharsets.UTF_8)));
	}
}
