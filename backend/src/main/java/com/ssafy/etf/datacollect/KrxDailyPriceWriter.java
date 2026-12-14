package com.ssafy.etf.datacollect;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 검증을 통과한 KRX 기준일 하나를 한 트랜잭션으로 저장한다 (data-pipeline.md 실패 단위). 하나라도 실패하면 그 기준일의 시세 행과 준비 테이블 변경이 모두
 * 취소된다.
 * <ul>
 *   <li>시세 행은 준비 테이블 없이 {@code etf_price_daily}에 바로 쌓는다(ADR 0030). 공개 전 신규 종목도 저장한다(FK 없음).</li>
 *   <li>{@code KRX_DAILY}: 처음 보이는 종목을 준비 테이블에 추가하고, 기존 종목의 종목명·KRX 기초지수명이 바뀌었으면 갱신하고 분류를 다시
 *   계산한다(Issue #207 리뷰).</li>
 *   <li>{@code KRX_BACKFILL}: 시세 행만 쓴다. 지난 날짜의 이름으로 현재 준비 테이블을 덮지 않고, 이미 폐지된 과거 종목을 추가하지 않는다.</li>
 * </ul>
 */
@Service
public class KrxDailyPriceWriter {

	private final KrxDailyPriceMapper mapper;
	private final EtfBaseAttributeService baseAttributeService;
	private final Clock clock;

	public KrxDailyPriceWriter(KrxDailyPriceMapper mapper, EtfBaseAttributeService baseAttributeService,
		Clock clock) {
		this.mapper = mapper;
		this.baseAttributeService = baseAttributeService;
		this.clock = clock;
	}

	/**
	 * @return 준비 테이블에 추가한 종목 수와 이름을 바꾼 종목 수
	 */
	@Transactional
	public Saved save(BatchJob job, LocalDate baseDate, List<KrxPriceRow> rows) {
		LocalDateTime now = LocalDateTime.ofInstant(clock.instant().truncatedTo(ChronoUnit.MICROS), ZoneOffset.UTC);
		if (!rows.isEmpty()) {
			mapper.upsertPrices(baseDate, rows, now);
		}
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
}
