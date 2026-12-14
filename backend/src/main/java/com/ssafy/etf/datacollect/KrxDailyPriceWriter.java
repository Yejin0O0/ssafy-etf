package com.ssafy.etf.datacollect;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 검증을 통과한 KRX 기준일 하나를 한 트랜잭션으로 저장한다 (data-pipeline.md 실패 단위). 하나라도 실패하면 그 기준일의 시세 행과 준비 테이블 변경이 모두
 * 취소된다.
 * <ul>
 *   <li>시세 행은 준비 테이블 없이 {@code etf_price_daily}에 바로 쌓는다(ADR 0030). 공개 전 신규 종목도 저장한다(FK 없음). 그 기준일의
 *   행은 이번 검증을 통과한 종목으로 통째로 바뀐다.</li>
 *   <li>{@code KRX_DAILY}: 처음 보이는 종목을 준비 테이블에 추가하고, 기존 종목의 종목명·KRX 기초지수명이 바뀌었으면 갱신하고 분류를 다시
 *   계산한다(Issue #207 리뷰).</li>
 *   <li>검증에서 제외한 종목은 같은 트랜잭션에서 {@code batch_failed_item}에 ④로 남긴다. 같은 (작업, 기준일)의 지난 시도가 남긴 실패 종목은
 *   먼저 지워 이번 결과만 남긴다.</li>
 *   <li>{@code KRX_BACKFILL}: 시세 행만 쓴다. 지난 날짜의 이름으로 현재 준비 테이블을 덮지 않고, 이미 폐지된 과거 종목을 추가하지 않는다.</li>
 *   <li>{@code KRX_DAILY}는 {@link #saveDaily}로 저장한다. 시세 행, 상장폐지 감지 결과, 그 기준일 {@code SUCCESS} 이력을 한 트랜잭션에서
 *   커밋한다(Issue #224). 커밋 전에 실패하면 셋 다 남지 않는다.</li>
 * </ul>
 */
@Service
public class KrxDailyPriceWriter {

	private final KrxDailyPriceMapper mapper;
	private final BatchFailedItemMapper failedItemMapper;
	private final EtfBaseAttributeService baseAttributeService;
	private final DelistingDetector delistingDetector;
	private final Clock clock;

	public KrxDailyPriceWriter(KrxDailyPriceMapper mapper, BatchFailedItemMapper failedItemMapper,
		EtfBaseAttributeService baseAttributeService, DelistingDetector delistingDetector, Clock clock) {
		this.mapper = mapper;
		this.failedItemMapper = failedItemMapper;
		this.baseAttributeService = baseAttributeService;
		this.delistingDetector = delistingDetector;
		this.clock = clock;
	}

	/**
	 * {@code KRX_DAILY} 기준일 하나를 저장하고, 같은 트랜잭션에서 상장폐지를 감지하고 이력을 {@code result}로 끝낸다. 검증에서 제외했지만
	 * 종목코드를 아는 종목(④)은 그날 목록에 있는 것으로 본다. 이력을 복구 목록에서 빼는 일은 커밋 뒤에 {@link BatchRunContext}가 한다.
	 */
	@Transactional
	public Daily saveDaily(BatchRunContext context, BatchAttempt attempt, LocalDate baseDate, List<KrxPriceRow> rows,
		Map<String, String> excludedTickers, boolean countChecked, BatchResult result) {
		Saved saved = write(BatchJob.KRX_DAILY, baseDate, rows, excludedTickers);
		Set<String> present = new HashSet<>(excludedTickers.keySet());
		rows.forEach(row -> present.add(row.ticker()));
		DelistingDetector.Detected detected = delistingDetector.detect(baseDate, present, countChecked);
		context.finishInTransaction(attempt, result);
		return new Daily(saved, detected);
	}

	/**
	 * @param excludedTickers 검증에서 제외한 종목코드와 사유
	 * @return 준비 테이블에 추가한 종목 수와 이름을 바꾼 종목 수
	 */
	@Transactional
	public Saved save(BatchJob job, LocalDate baseDate, List<KrxPriceRow> rows, Map<String, String> excludedTickers) {
		return write(job, baseDate, rows, excludedTickers);
	}

	private Saved write(BatchJob job, LocalDate baseDate, List<KrxPriceRow> rows, Map<String, String> excludedTickers) {
		LocalDateTime now = LocalDateTime.ofInstant(clock.instant().truncatedTo(ChronoUnit.MICROS), ZoneOffset.UTC);
		// 그 기준일을 이번 검증 결과로 통째로 바꾼다. 지난 시도에서 저장했지만 이번에 제외된 종목의 행이 남지 않게 한다
		mapper.deletePrices(baseDate);
		if (!rows.isEmpty()) {
			mapper.upsertPrices(baseDate, rows, now);
		}
		mapper.deleteFailedItems(job, baseDate);
		excludedTickers.forEach((ticker, reason) -> failedItemMapper.upsert(job, baseDate, ticker,
			BatchErrorType.VALIDATION, reason, now));
		if (job != BatchJob.KRX_DAILY) {
			return new Saved(0, 0);
		}
		Map<String, EtfStagingKrxName> staged = mapper.findStagingKrxNames().stream()
			.collect(Collectors.toMap(EtfStagingKrxName::ticker, Function.identity()));
		int added = 0;
		int renamed = 0;
		for (KrxPriceRow row : rows) {
			EtfStagingKrxName current = staged.get(row.ticker());
			if (current == null) {
				mapper.insertStaging(row, now);
				added++;
			} else if (!Objects.equals(current.name(), row.name())
				|| !Objects.equals(current.indexNameKrx(), row.indexName())) {
				mapper.updateStagingKrxNames(row, now);
				baseAttributeService.reclassify(row.ticker());
				renamed++;
			}
		}
		return new Saved(added, renamed);
	}

	public record Saved(int addedCount, int renamedCount) {
	}

	public record Daily(Saved saved, DelistingDetector.Detected detected) {
	}
}
