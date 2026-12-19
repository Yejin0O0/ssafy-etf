package com.ssafy.etf.updates;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.time.Clock;
import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;

/**
 * 서버 시작 때 금통위 결정회의 일정 시드({@code updates/bok-rate-meeting.csv})를 {@code bok_rate_meeting}에 넣는다 (ERD 9절, Issue #350).
 * 한국은행이 공개한 일정이라 레포에 둔다. 다시 켜도 행이 늘지 않는다. 오늘 뒤의 결정일은 시드가 원본이라, 시드에서 뺀 날(취소·변경)은 DB에서도 지운다.
 */
@Component
class BokRateMeetingSeedLoader implements ApplicationRunner {

	private static final Logger log = LoggerFactory.getLogger(BokRateMeetingSeedLoader.class);

	static final String SEED = "updates/bok-rate-meeting.csv";

	private final BokRateMeetingMapper mapper;
	private final Clock clock;

	BokRateMeetingSeedLoader(BokRateMeetingMapper mapper, Clock clock) {
		this.mapper = mapper;
		this.clock = clock;
	}

	@Override
	public void run(ApplicationArguments args) {
		List<BokRateMeeting> meetings;
		try (InputStream input = new ClassPathResource(SEED).getInputStream()) {
			meetings = BokRateMeetingSeed.read(input);
		} catch (IOException e) {
			throw new UncheckedIOException("금통위 일정 시드를 열지 못했다", e);
		}
		if (meetings.isEmpty()) {
			// 빈 시드로 앞으로의 일정을 모두 지우지 않는다
			log.error("금통위 일정 시드가 비어 있어 넣지 않았다: {}", SEED);
			return;
		}
		mapper.upsertAll(meetings);
		int removed = mapper.deleteFutureExcept(clock.instant().atZone(UpdateWindow.KOREA).toLocalDate(), meetings);
		log.info("금통위 일정 시드를 넣었습니다: count={}, removedFuture={}", meetings.size(), removed);
	}
}
