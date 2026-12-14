package com.ssafy.etf.datacollect;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

/**
 * 서버 시작 때 휴장일 CSV를 {@code market_holiday}에 넣는다 (data-pipeline.md '휴장일', Issue #210).
 * <p>
 * KRX 휴장일 페이지에서 받은 자료라 Git에 올리지 않는다(레포가 공개 저장소다). 파일은 노트북마다 각자 두고(ADR 0029), 기본 위치는 작업 폴더({@code backend/})의
 * {@code market-holiday.csv}다. 파일이 없으면 경고만 남기고 넘어간다.
 */
// 초기 적재처럼 서버 시작 때 거래일을 계산하는 다른 러너보다 먼저 휴장일을 넣는다
@Order(Ordered.HIGHEST_PRECEDENCE)
@Component
class MarketHolidaySeedLoader implements ApplicationRunner {

	private static final Logger log = LoggerFactory.getLogger(MarketHolidaySeedLoader.class);

	private final TradingCalendarService service;
	private final Path seedFile;

	MarketHolidaySeedLoader(TradingCalendarService service,
		@Value("${etf.market-holiday.seed-file}")
		String seedFile) {
		this.service = service;
		this.seedFile = Path.of(seedFile);
	}

	@Override
	public void run(ApplicationArguments args) {
		if (!Files.isRegularFile(seedFile)) {
			log.warn("휴장일 CSV가 없어 휴장일을 넣지 않았습니다. 거래일은 이미 넣은 휴장일로 계산합니다: file={}", seedFile.toAbsolutePath());
			return;
		}
		List<MarketHoliday> holidays = MarketHolidaySeed.parse(readLines());
		service.saveHolidays(holidays);
		log.info("휴장일 CSV를 넣었습니다: file={}, count={}", seedFile.toAbsolutePath(), holidays.size());
	}

	private List<String> readLines() {
		try {
			return Files.readAllLines(seedFile, StandardCharsets.UTF_8);
		} catch (IOException e) {
			throw new UncheckedIOException("휴장일 CSV를 읽지 못했습니다: " + seedFile.toAbsolutePath(), e);
		}
	}
}
