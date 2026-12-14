package com.ssafy.etf.datacollect;

import java.time.Clock;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import com.ssafy.etf.datacollect.EtfroCallException.Kind;

import tools.jackson.databind.JsonNode;

/**
 * 상장폐지로 감지한 종목의 폐지일을 ETFro 종목 JSON의 {@code delisted.date}에서 찾아 준비 테이블에 기록한다 (Issue #258, data-pipeline.md
 * 신규 상장·상장폐지). 일상 수집이 KRX 단계 뒤에 부른다. 공통 실행 잠금 안에서 부른다.
 * <ul>
 * <li>대상은 상장폐지이고 폐지일이 비어 있으며 감지일이 목표 거래일에서 {@link #RETRY_WINDOW_DAYS}일 안인 종목이다. 폐지 종목 JSON은 폐지 뒤 약
 * 4개월이면 404가 되므로 그 뒤로는 부르지 않는다.</li>
 * <li>404·{@code delisted} 없음은 못 찾은 것이다. 비워 두고 다음 배치에서 다시 찾는다. 폐지일이 목표 거래일보다 늦으면 지금 폐지 건과 맞지
 * 않아 기록하지 않는다.</li>
 * <li>종목 사이와 마지막 호출 뒤에 호출 간격을 둔다. 바로 뒤 ETFro 상품 정보 수집의 첫 호출과의 간격이다.</li>
 * <li>①은 ETFro 수집과 같이 간격을 늘려 3회까지 다시 부르고, 그래도 실패하면 그 종목만 건너뛴다. ③이면 남은 종목을 부르지 않는다.</li>
 * <li>이력({@code batch_run_log})·실패 종목({@code batch_failed_item})은 남기지 않는다. 대상 자체가 다음 배치의 재시도 목록이고, ETFro 수집의
 * 1% 판정·공개 조건과 섞지 않는다.</li>
 * </ul>
 * 로그에는 건수와 종목코드만 남기고 폐지일·응답 값은 남기지 않는다.
 */
@Service
public class DelistedDateCollectionService {

	private static final Logger log = LoggerFactory.getLogger(DelistedDateCollectionService.class);

	/** 감지일에서 이 일수가 지나면 부르지 않는다. 폐지 종목 JSON이 남는 약 4개월(C8)에 여유를 둔 값이다 */
	static final int RETRY_WINDOW_DAYS = 180;

	private final EtfroClient client;
	private final DelistedDateMapper mapper;
	private final Duration callInterval;
	private final Sleeper sleeper;
	private final Clock clock;

	public DelistedDateCollectionService(EtfroClient client, DelistedDateMapper mapper, EtfroProperties properties,
		Sleeper sleeper, Clock clock) {
		this.client = client;
		this.mapper = mapper;
		this.callInterval = properties.callInterval();
		this.sleeper = sleeper;
		this.clock = clock;
	}

	/**
	 * @param targetDate 목표 거래일 T. 재시도 기한을 이 날짜에서 센다
	 */
	public void collect(LocalDate targetDate) {
		List<String> tickers = mapper.findTickersToLookUp(targetDate.minusDays(RETRY_WINDOW_DAYS));
		if (tickers.isEmpty()) {
			return;
		}
		LocalDateTime now = LocalDateTime.ofInstant(clock.instant().truncatedTo(ChronoUnit.MICROS), ZoneOffset.UTC);
		Counts counts = new Counts();
		for (int i = 0; i < tickers.size(); i++) {
			if (i > 0) {
				sleeper.sleep(callInterval);
			}
			String ticker = tickers.get(i);
			if (!lookUp(ticker, targetDate, now, counts)) {
				log.warn("ETFro 인증·요청 오류로 상장폐지일 조회를 멈춘다. 다음 배치에서 다시 찾는다: targetDate={}, ticker={}", targetDate,
					ticker);
				break;
			}
		}
		// 바로 뒤 ETFro 상품 정보 수집의 첫 호출과도 호출 간격을 둔다
		sleeper.sleep(callInterval);
		log.info("상장폐지일 조회 끝: targetDate={}, 대상={}, 기록={}, 못 찾음={}, 건너뜀={}", targetDate, tickers.size(),
			counts.recorded, counts.notFound, counts.skipped);
	}

	/** @return 다음 종목을 계속 부를지. ③이면 {@code false} */
	private boolean lookUp(String ticker, LocalDate targetDate, LocalDateTime now, Counts counts) {
		String body;
		try {
			body = fetchWithRetry(ticker);
		} catch (EtfroCallException e) {
			switch (e.kind()) {
				case AUTH_REQUEST -> {
					return false;
				}
				case NOT_FOUND -> counts.notFound++;
				default -> {
					log.warn("상장폐지일 조회 실패로 건너뛴다: ticker={}, {}", ticker, e.getMessage());
					counts.skipped++;
				}
			}
			return true;
		}

		EtfroDelistedDateParser.Result result;
		try {
			JsonNode tree = EtfroProductParser.readTree(body);
			result = EtfroDelistedDateParser.parse(tree);
		} catch (RuntimeException e) {
			log.warn("상장폐지일 응답 JSON을 읽을 수 없어 건너뛴다: ticker={}", ticker);
			counts.skipped++;
			return true;
		}
		if (!ticker.equals(result.code())) {
			log.warn("상장폐지일 응답 종목코드가 없거나 요청과 달라 건너뛴다: ticker={}", ticker);
			counts.skipped++;
			return true;
		}
		if (result.delistedOn() == null) {
			counts.notFound++;
			return true;
		}
		if (result.delistedOn().isAfter(targetDate)) {
			// 감지는 목록에서 빠진 뒤라 폐지일이 목표 거래일보다 늦을 수 없다. 지금 폐지 건과 맞지 않는 값은 기록하지 않는다
			log.warn("상장폐지일이 목표 거래일보다 늦어 건너뛴다: ticker={}", ticker);
			counts.skipped++;
			return true;
		}
		mapper.recordDelistedOn(ticker, result.delistedOn(), now);
		counts.recorded++;
		return true;
	}

	/** ①(일시적 실패·429)만 ETFro 수집과 같은 간격으로 다시 부른다. 그 밖의 실패와 마지막 재시도의 실패는 그대로 던진다 */
	private String fetchWithRetry(String ticker) {
		for (int retry = 0;; retry++) {
			try {
				return client.fetch(ticker);
			} catch (EtfroCallException e) {
				boolean retryable = e.kind() == Kind.TRANSIENT || e.kind() == Kind.RATE_LIMITED;
				if (!retryable || retry == EtfroCollectionService.MAX_RETRIES) {
					throw e;
				}
				sleeper.sleep(EtfroCollectionService.FIRST_RETRY_INTERVAL.multipliedBy(1L << retry));
			}
		}
	}

	private static final class Counts {

		private int recorded;
		private int notFound;
		private int skipped;
	}
}
