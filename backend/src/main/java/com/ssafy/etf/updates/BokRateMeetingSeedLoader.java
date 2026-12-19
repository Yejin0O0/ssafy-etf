package com.ssafy.etf.updates;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;

/**
 * 서버 시작 때 금통위 결정회의 일정 시드({@code updates/bok-rate-meeting.csv})를 {@code bok_rate_meeting}에 넣는다 (ERD 9절, Issue #350).
 * 한국은행이 공개한 일정이라 레포에 둔다. 다시 켜도 행이 늘지 않는다.
 */
@Component
class BokRateMeetingSeedLoader implements ApplicationRunner {

	private static final Logger log = LoggerFactory.getLogger(BokRateMeetingSeedLoader.class);

	static final String SEED = "updates/bok-rate-meeting.csv";

	private final BokRateMeetingMapper mapper;

	BokRateMeetingSeedLoader(BokRateMeetingMapper mapper) {
		this.mapper = mapper;
	}

	@Override
	public void run(ApplicationArguments args) {
		List<BokRateMeeting> meetings;
		try (InputStream input = new ClassPathResource(SEED).getInputStream()) {
			meetings = BokRateMeetingSeed.read(input);
		} catch (IOException e) {
			throw new UncheckedIOException("금통위 일정 시드를 열지 못했다", e);
		}
		if (!meetings.isEmpty()) {
			mapper.upsertAll(meetings);
		}
		log.info("금통위 일정 시드를 넣었습니다: count={}", meetings.size());
	}
}
