package com.ssafy.etf.datacollect;

import java.time.Duration;
import java.time.LocalDate;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import com.ssafy.etf.datacollect.EtfroCallException.Kind;
import com.ssafy.etf.datacollect.EtfroProductDetail.ListShape;

import tools.jackson.databind.JsonNode;

/**
 * 목표 거래일의 ETFro 상품 정보를 종목마다 한 번씩 받아 검증하고 저장한다 (Issue #216, data-pipeline.md ETFro 종목 실패·재시도·호출 간격). 이력은
 * {@code ETFRO_DAILY}다. 공통 실행 잠금 안에서 부른다.
 * <ul>
 * <li>대상은 준비 테이블의 상장 종목이다. 그 목표 거래일에 이미 저장한 종목과 ④ 종목은 다시 부르지 않는다. 첫 실행, {@code PARTIAL} 재실행(①·② 종목), ③
 * 뒤 수동 갱신(③ 종목·미호출 종목·①② 종목)이 이 규칙 하나로 정해진다.</li>
 * <li>①(네트워크 오류·타임아웃·5xx·429)은 간격을 늘려 3회까지 다시 부른다. ③은 다시 부르지 않고 작업을 {@code FAILED}로 멈춘다(1% 판정에 넣지
 * 않는다).</li>
 * <li>실패 종목(①·②·④)은 {@code batch_failed_item}에 남고, 실패율은 그 목표 거래일에 남은 행으로 센다. 1% 이하면 {@code SUCCESS}, 넘으면
 * {@code PARTIAL}이다.</li>
 * </ul>
 * 로그에는 종목명과 응답 수치를 남기지 않는다.
 */
@Service
public class EtfroCollectionService {

	private static final Logger log = LoggerFactory.getLogger(EtfroCollectionService.class);

	/** ①을 같은 실행 안에서 다시 부르는 횟수(data-pipeline.md 재시도) */
	static final int MAX_RETRIES = 3;
	/** 첫 재시도 전 간격. 재시도마다 두 배로 늘린다 */
	static final Duration FIRST_RETRY_INTERVAL = Duration.ofSeconds(1);
	/** 실패 종목이 대상의 이 비율(%)을 넘으면 PARTIAL. 시작값이다(data-pipeline.md 성공 기준) */
	private static final int FAILURE_TOLERANCE_PERCENT = 1;

	private final EtfroClient client;
	private final EtfroProductStore store;
	private final EtfroStagingMapper stagingMapper;
	private final BatchFailedItemMapper failedItemMapper;
	private final BatchRunLogMapper runLogMapper;
	private final Duration callInterval;
	private final Sleeper sleeper;

	public EtfroCollectionService(EtfroClient client, EtfroProductStore store, EtfroStagingMapper stagingMapper,
		BatchFailedItemMapper failedItemMapper, BatchRunLogMapper runLogMapper, EtfroProperties properties,
		Sleeper sleeper) {
		this.client = client;
		this.store = store;
		this.stagingMapper = stagingMapper;
		this.failedItemMapper = failedItemMapper;
		this.runLogMapper = runLogMapper;
		this.callInterval = properties.callInterval();
		this.sleeper = sleeper;
	}

	/**
	 * @param context 공통 실행 잠금을 가진 실행의 이력
	 * @param targetDate 목표 거래일 T
	 * @return 이번에 기록한 {@code ETFRO_DAILY} 상태. 이미 {@code SUCCESS}인 목표 거래일이면 부르지 않고 {@code SUCCESS}
	 */
	public BatchStatus collect(BatchRunContext context, LocalDate targetDate) {
		BatchRunLog previous = runLogMapper.find(BatchJob.ETFRO_DAILY, targetDate);
		if (previous != null && previous.status() == BatchStatus.SUCCESS) {
			log.info("ETFro 수집이 이미 성공한 목표 거래일이라 건너뛴다: targetDate={}", targetDate);
			return BatchStatus.SUCCESS;
		}
		BatchAttempt attempt = context.start(BatchJob.ETFRO_DAILY, targetDate);
		int total = stagingMapper.countTargets();
		List<String> tickers = stagingMapper.findTickersToCall(targetDate);
		log.info("ETFro 수집 시작: targetDate={}, 대상={}, 호출={}", targetDate, total, tickers.size());

		ShapeCounts shapes = new ShapeCounts();
		for (int i = 0; i < tickers.size(); i++) {
			if (i > 0) {
				sleeper.sleep(callInterval);
			}
			String ticker = tickers.get(i);
			try {
				collectOne(context, ticker, targetDate, shapes);
			} catch (AuthRequestStop stop) {
				shapes.log();
				log.warn("ETFro 인증·요청 오류로 수집을 멈춘다. 담당자가 확인한 뒤 수동 갱신한다: targetDate={}, ticker={}, {}",
					targetDate, ticker, stop.getMessage());
				context.finish(attempt, BatchResult.failed(BatchErrorType.AUTH_REQUEST, stop.getMessage()));
				return BatchStatus.FAILED;
			}
		}
		shapes.log();

		int failed = failedItemMapper.findAll(BatchJob.ETFRO_DAILY, targetDate).size();
		boolean withinTolerance = (long)failed * 100 <= (long)total * FAILURE_TOLERANCE_PERCENT;
		BatchStatus status = withinTolerance ? BatchStatus.SUCCESS : BatchStatus.PARTIAL;
		BatchErrorType errorType = withinTolerance ? null : BatchErrorType.PARTIAL_FAILURE;
		context.finish(attempt, new BatchResult(status, total, Math.max(total - failed, 0), failed, errorType, null));
		log.info("ETFro 수집 끝: targetDate={}, status={}, 대상={}, 실패={}", targetDate, status, total, failed);
		return status;
	}

	private void collectOne(BatchRunContext context, String ticker, LocalDate targetDate, ShapeCounts shapes) {
		String body;
		try {
			body = fetchWithRetry(ticker);
		} catch (EtfroCallException e) {
			switch (e.kind()) {
				case AUTH_REQUEST -> throw new AuthRequestStop(e.getMessage());
				case NOT_FOUND -> fail(context, ticker, targetDate, BatchErrorType.NOT_REFLECTED,
					"ETFro에 종목이 없다: " + e.getMessage());
				default -> fail(context, ticker, targetDate, BatchErrorType.TRANSIENT_CALL,
					MAX_RETRIES + "회 재시도 뒤 실패: " + e.getMessage());
			}
			return;
		}

		JsonNode tree;
		try {
			tree = EtfroProductParser.readTree(body);
		} catch (RuntimeException e) {
			fail(context, ticker, targetDate, BatchErrorType.VALIDATION, "응답 JSON을 읽을 수 없다");
			return;
		}
		EtfroProductDetail detail = EtfroProductDetailParser.parse(tree);
		if (!ticker.equals(detail.code())) {
			fail(context, ticker, targetDate, BatchErrorType.VALIDATION, "응답 종목코드가 없거나 요청과 다르다");
			return;
		}
		// 잠정 규칙: as_of가 T가 아니면 미반영이다(data-pipeline.md 검증 규칙, 미결 C12)
		if (!targetDate.equals(detail.asOf())) {
			fail(context, ticker, targetDate, BatchErrorType.NOT_REFLECTED, "as_of가 목표 거래일이 아니다");
			return;
		}
		try {
			store.save(ticker, tree, detail, targetDate);
		} catch (RuntimeException e) {
			// 같은 날 다시 받아도 결과가 같으므로 ④로 남긴다. 예외 메시지에 값이 들어 있을 수 있어 종류만 남긴다
			log.warn("ETFro 종목 저장 실패: ticker={}, cause={}", ticker, e.getClass().getSimpleName());
			fail(context, ticker, targetDate, BatchErrorType.VALIDATION, "저장 실패: " + e.getClass().getSimpleName());
			return;
		}
		context.clearFailedItem(BatchJob.ETFRO_DAILY, targetDate, ticker);
		shapes.count(detail);
	}

	/** ①(일시적 실패·429)만 간격을 늘려 다시 부른다. 그 밖의 실패와 마지막 재시도의 실패는 그대로 던진다 */
	private String fetchWithRetry(String ticker) {
		for (int retry = 0;; retry++) {
			try {
				return client.fetch(ticker);
			} catch (EtfroCallException e) {
				boolean retryable = e.kind() == Kind.TRANSIENT || e.kind() == Kind.RATE_LIMITED;
				if (!retryable || retry == MAX_RETRIES) {
					throw e;
				}
				sleeper.sleep(FIRST_RETRY_INTERVAL.multipliedBy(1L << retry));
			}
		}
	}

	private static void fail(BatchRunContext context, String ticker, LocalDate targetDate, BatchErrorType type,
		String message) {
		context.recordFailedItem(BatchJob.ETFRO_DAILY, targetDate, ticker, type, message);
	}

	/** ③으로 작업을 멈출 때 쓴다 */
	private static final class AuthRequestStop extends RuntimeException {

		AuthRequestStop(String message) {
			super(message, null, false, false);
		}
	}

	/**
	 * 저장한 종목의 구성종목 배열 모양별 종목 수. 빈 배열과 필드 없음의 뜻을 실측으로 확인하는 데 쓴다(field-mapping.md 남은 일 4). 종목코드·값은 남기지 않는다.
	 */
	private static final class ShapeCounts {

		private final Map<ListShape, Integer> items = new EnumMap<>(ListShape.class);
		private final Map<ListShape, Integer> top = new EnumMap<>(ListShape.class);

		void count(EtfroProductDetail detail) {
			items.merge(detail.itemsShape(), 1, Integer::sum);
			top.merge(detail.topShape(), 1, Integer::sum);
		}

		void log() {
			EtfroCollectionService.log.info(
				"ETFro 구성종목 응답: 전체 구성종목 빈 배열={}, 전체 구성종목 필드 없음={}, 상위 구성종목 빈 배열={}, 상위 구성종목 필드 없음={}",
				items.getOrDefault(ListShape.EMPTY, 0), items.getOrDefault(ListShape.MISSING, 0),
				top.getOrDefault(ListShape.EMPTY, 0), top.getOrDefault(ListShape.MISSING, 0));
		}
	}
}
