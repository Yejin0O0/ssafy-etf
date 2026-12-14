package com.ssafy.etf.datacollect;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.ssafy.etf.datacollect.EtfroProductDetail.Distribution;
import com.ssafy.etf.datacollect.EtfroProductDetail.TopHolding;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * 검증을 통과한 ETFro 종목 응답 하나를 한 트랜잭션으로 저장한다 (Issue #216, data-pipeline.md 저장 방식·실패 단위).
 * <ul>
 * <li>기본 속성·분류는 #207의 {@link EtfBaseAttributeService}로 같은 트랜잭션에서 반영한다.</li>
 * <li>보수·전체 구성종목·분배금은 준비 테이블에만 쓴다. 공개 테이블은 공개 단계가 옮긴다(ADR 0030).</li>
 * <li>상위 10종목은 (종목, 목표 거래일) 스냅샷으로 쌓는다. 같은 날을 다시 저장하면 그날 행만 바꾼다.</li>
 * <li>마지막에 {@code etfro_last_success_date}를 목표 거래일로 두고, 그 종목의 그 목표 거래일 실패 행을 지운다(ADR 0028).</li>
 * </ul>
 */
@Service
public class EtfroProductStore {

	private static final Logger log = LoggerFactory.getLogger(EtfroProductStore.class);

	private static final JsonMapper JSON = JsonMapper.builder().build();
	private static final BigDecimal HUNDRED_PERCENT = BigDecimal.valueOf(100);

	private final EtfBaseAttributeService baseAttributeService;
	private final EtfroStagingMapper mapper;
	private final BatchFailedItemMapper failedItemMapper;
	private final Clock clock;

	public EtfroProductStore(EtfBaseAttributeService baseAttributeService, EtfroStagingMapper mapper,
		BatchFailedItemMapper failedItemMapper, Clock clock) {
		this.baseAttributeService = baseAttributeService;
		this.mapper = mapper;
		this.failedItemMapper = failedItemMapper;
		this.clock = clock;
	}

	/**
	 * @param ticker 종목코드
	 * @param response ETFro 응답 트리({@link EtfroProductParser#readTree}). 기본 속성 반영에 쓴다
	 * @param detail 같은 응답에서 읽은 보수·구성종목·분배금
	 * @param targetDate 목표 거래일
	 * @throws StagingRowMissingException 준비 테이블에 종목이 없을 때
	 */
	@Transactional
	public void save(String ticker, JsonNode response, EtfroProductDetail detail, LocalDate targetDate) {
		LocalDateTime now = LocalDateTime.ofInstant(clock.instant().truncatedTo(ChronoUnit.MICROS), ZoneOffset.UTC);
		baseAttributeService.apply(ticker, response, targetDate);

		EtfroProductDetail.Fee fee = detail.fee();
		String components = fee.components() == null ? null : JSON.writeValueAsString(fee.components());
		mapper.upsertFee(ticker, fee, components, detail.asOf());

		mapper.deleteHoldings(ticker);
		if (!detail.holdings().isEmpty()) {
			mapper.insertHoldings(ticker, detail.holdings());
		}

		mapper.deleteTopSnapshot(ticker, targetDate);
		if (!detail.topHoldings().isEmpty()) {
			mapper.insertTopSnapshot(ticker, targetDate, detail.topHoldings());
			warnIfTopWeightOverHundred(ticker, detail.topHoldings());
		}

		upsertDistributions(ticker, detail.distributions(), now);

		if (mapper.markSuccess(ticker, targetDate, detail.holdingsAsOf(), now) == 0) {
			throw new StagingRowMissingException(ticker);
		}
		// 성공 기록과 같은 트랜잭션에서 지운다. 사이에 서버가 꺼져 성공일과 실패 행이 함께 남으면 그 종목은 다시 부르지 않는데 실패 수에는 남는다
		failedItemMapper.delete(BatchJob.ETFRO_DAILY, targetDate, ticker);
	}

	/** 저장은 하고 경고만 남긴다. 비중 값은 남기지 않는다(data-pipeline.md 실제 데이터 노출 금지) */
	private static void warnIfTopWeightOverHundred(String ticker, List<TopHolding> topHoldings) {
		BigDecimal sum = topHoldings.stream()
			.map(TopHolding::weight)
			.filter(Objects::nonNull)
			.reduce(BigDecimal.ZERO, BigDecimal::add);
		if (sum.compareTo(HUNDRED_PERCENT) > 0) {
			log.warn("상위 10종목 비중 합계가 100%를 넘는다. 저장은 한다: ticker={}", ticker);
		}
	}

	/** (종목코드, 지급기준일)로 upsert한다. 응답에서 빠진 과거 건은 지우지 않는다. 바뀐 건은 항목 이름만 로그에 남긴다 */
	private void upsertDistributions(String ticker, List<Distribution> distributions, LocalDateTime now) {
		if (distributions.isEmpty()) {
			return;
		}
		Map<LocalDate, Distribution> stored = mapper.findDistributions(ticker)
			.stream()
			.collect(Collectors.toMap(Distribution::recordDate, Function.identity()));
		for (Distribution distribution : distributions) {
			Distribution before = stored.get(distribution.recordDate());
			if (before != null) {
				List<String> changed = new ArrayList<>();
				if (!Objects.equals(before.payDate(), distribution.payDate())) {
					changed.add("실지급일");
				}
				if (!sameAmount(before.amountPerShare(), distribution.amountPerShare())) {
					changed.add("주당 분배금");
				}
				if (!changed.isEmpty()) {
					log.info("분배금이 바뀌었다: ticker={}, recordDate={}, changed={}", ticker, distribution.recordDate(),
						changed);
				}
			}
			mapper.upsertDistribution(ticker, distribution, now);
		}
	}

	private static boolean sameAmount(BigDecimal before, BigDecimal after) {
		return before == null ? after == null : after != null && before.compareTo(after) == 0;
	}
}
