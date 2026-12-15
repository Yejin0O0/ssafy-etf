package com.ssafy.etf.etf;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.ssafy.etf.datacollect.Region;
import com.ssafy.etf.datacollect.TradingCalendar;
import com.ssafy.etf.datacollect.TradingCalendarService;
import com.ssafy.etf.global.exception.BusinessException;

import tools.jackson.databind.json.JsonMapper;

/**
 * ETF 상세 조회 (MVP-D01·D02·D03·D04·D05·D06·D07). 지연은 영역마다 서버가 판단한다: 가격은 공개 기준일, 수익률·구성종목·비용·분배금은 그 종목의 ETFro
 * 마지막 성공 수집일을 기대 기준일과 비교한다(운용사 공시가 늦어 구성 기준일이 오래된 것은 지연이 아니다).
 */
@Service
public class EtfDetailService {

	private static final Logger log = LoggerFactory.getLogger(EtfDetailService.class);
	private static final JsonMapper JSON = JsonMapper.builder().build();
	/** 기대 기준일보다 이만큼 이상 늦으면 지연이다 (MVP-D07) */
	private static final int DELAY_TRADING_DAYS = 1;

	/** 운용사가 구성종목을 모두 공개했다는 공개 범위 값 (MVP-D03) */
	private static final String ALL_DISCLOSED = "all";

	/** 분배금 지급 내역으로 보여주는 최대 건수 (MVP-D06) */
	private static final int DISTRIBUTION_LIMIT = 12;

	private final EtfDetailMapper mapper;
	private final TradingCalendarService tradingCalendarService;
	private final Clock clock;

	public EtfDetailService(EtfDetailMapper mapper, TradingCalendarService tradingCalendarService, Clock clock) {
		this.mapper = mapper;
		this.tradingCalendarService = tradingCalendarService;
		this.clock = clock;
	}

	@Transactional(readOnly = true)
	public EtfDetailResponse get(String ticker) {
		EtfDetailRow row = mapper.findByTicker(ticker);
		if (row == null) {
			throw new BusinessException(EtfErrorCode.ETF_NOT_FOUND, "종목코드 " + ticker + "인 ETF가 없습니다.");
		}
		TradingCalendar calendar = tradingCalendarService.calendar();
		LocalDate expectedBaseDate = calendar.expectedBaseDate(clock.instant());
		Delay delay = new Delay(calendar, expectedBaseDate);
		return new EtfDetailResponse(row.ticker(), row.name(), row.issuer(), indexName(row), row.assetClass(),
			row.region(), themes(row.ticker(), row.themes()), row.currencyHedged(), row.listedDate(),
			row.listingStatus(), row.delistedOn(), price(row, delay, mapper.findPublishedBaseDate()),
			returns(row, delay), holdings(row, delay), distributions(row, delay), risk(row), fees(row, delay),
			missingReasons(row));
	}

	private static String indexName(EtfDetailRow row) {
		return row.indexNameKrx() != null ? row.indexNameKrx() : row.indexNameEtfro();
	}

	/** 상장폐지는 마지막 종가와 그 날짜만 보여주고, 지난 값을 현재 값처럼 보이게 하는 배지는 붙이지 않는다 (MVP-D01) */
	private static EtfDetailPrice price(EtfDetailRow row, Delay delay, LocalDate publishedBaseDate) {
		if (row.delisted()) {
			return new EtfDetailPrice(row.closePrice(), null, null, false, row.priceBaseDate(), EtfDataSource.KRX,
				false);
		}
		boolean stale = Boolean.TRUE.equals(row.stale());
		// 종가 미갱신이면 '지연' 대신 '종가 미갱신'만 표시하고, 종가 자체가 없으면 결측이라 지연으로 보지 않는다 (MVP-D07)
		boolean delayed = !stale && row.priceBaseDate() != null && delay.isLate(publishedBaseDate);
		return new EtfDetailPrice(row.closePrice(), stale ? null : EtfRowValues.ratio(row.changeRate()),
			row.netAssets(), stale, row.priceBaseDate(), EtfDataSource.KRX, delayed);
	}

	/** 상장폐지는 지난 수익률을 현재 값처럼 보이지 않게 값과 기준일을 모두 비운다 (MVP-D01) */
	private static EtfDetailReturns returns(EtfDetailRow row, Delay delay) {
		if (row.delisted()) {
			return new EtfDetailReturns(null, null, null, null, null, EtfDataSource.ETFRO, false);
		}
		return new EtfDetailReturns(EtfRowValues.ratio(row.return1m()), EtfRowValues.ratio(row.return3m()),
			EtfRowValues.ratio(row.return1y()), EtfRowValues.ratio(row.return2y()), row.etfroAsOf(),
			EtfDataSource.ETFRO, delay.isLate(row.etfroLastSuccessDate()));
	}

	/** 상장폐지는 지난 구성종목을 현재 값처럼 보이지 않게 목록을 비운다 (MVP-D01) */
	private EtfDetailHoldings holdings(EtfDetailRow row, Delay delay) {
		if (row.delisted()) {
			return new EtfDetailHoldings(List.of(), null, EtfDataSource.ETFRO, false, false);
		}
		List<EtfDetailHoldingRow> rows = mapper.findHoldings(row.ticker());
		List<EtfDetailHolding> items = rows.stream()
			.map(holding -> new EtfDetailHolding(holding.holdingRank(), holdingName(holding),
				EtfRowValues.ratio(holding.weight()), holding.cashOrDerivative()))
			.toList();
		return new EtfDetailHoldings(items, row.holdingsAsOf(), EtfDataSource.ETFRO,
			delay.isLate(row.etfroLastSuccessDate()), partiallyDisclosed(row, rows));
	}

	/**
	 * 공개 범위가 'all'(대소문자 무시)이 아니거나 전체 종목 수가 받은 종목 수보다 크면 일부 공개다. 빈 공개 범위는 없는 것으로 본다.
	 * 받은 종목 수는 현금·파생 행을 뺀다. ETFro {@code holdings.count} 밖의 순위 없는 행이 현금·파생 행으로 저장되기 때문이다 (MVP-D03, #250).
	 * 구성종목을 받지 못했으면(행 없음) 영역 전체가 미확인이라 일부 공개로 보지 않는다.
	 */
	private static boolean partiallyDisclosed(EtfDetailRow row, List<EtfDetailHoldingRow> rows) {
		if (rows.isEmpty()) {
			return false;
		}
		String policy = row.holdingsDisclosurePolicy();
		if (policy != null && !policy.isBlank() && !ALL_DISCLOSED.equalsIgnoreCase(policy)) {
			return true;
		}
		long received = rows.stream().filter(holding -> !holding.cashOrDerivative()).count();
		return row.holdingsCount() != null && row.holdingsCount() > received;
	}

	private static String holdingName(EtfDetailHoldingRow holding) {
		return holding.nameKo() != null ? holding.nameKo() : holding.name();
	}

	/** 상장폐지는 지난 위험 수준을 현재 값처럼 보이지 않게 값을 모두 비운다 (MVP-D01) */
	private static EtfDetailRisk risk(EtfDetailRow row) {
		if (row.delisted()) {
			return EtfDetailRisk.empty();
		}
		return new EtfDetailRisk(row.riskLevel(), row.riskMethod(), row.riskWeeksUsed(), row.riskCalcPeriodStart(),
			row.riskCalcPeriodEnd(), row.riskCalcBaseDate(), row.yieldMultiple());
	}

	/**
	 * 상장폐지는 수익률과 같이 값과 기준일을 비운다 (MVP-D01). 보수 기준일은 원래 드물게 바뀌므로 지연은 ETFro 수집으로만 보고,
	 * 보수 값과 기준일이 모두 없으면(보수 행 없음) 결측이라 지연으로 보지 않는다 (MVP-D07). 기준일만 없는 행은 지연을 판단한다.
	 */
	private static EtfDetailFees fees(EtfDetailRow row, Delay delay) {
		if (row.delisted()) {
			return new EtfDetailFees(null, null, null, null, EtfDataSource.ETFRO, false);
		}
		boolean hasFees = row.totalFee() != null || row.ter() != null || row.tradingCost() != null
			|| row.feeAsOf() != null;
		boolean delayed = hasFees && delay.isLate(row.etfroLastSuccessDate());
		return new EtfDetailFees(EtfRowValues.ratio(row.totalFee()), EtfRowValues.ratio(row.ter()),
			EtfRowValues.ratio(row.tradingCost()), row.feeAsOf(), EtfDataSource.ETFRO, delayed);
	}

	/**
	 * 분배금 영역. 지급 내역은 ETFro 최근 목록에서 빠진 과거 건도 포함한 DB 행 기준이고, 상장폐지는 지난 내역을 현재 값처럼 보이지 않게
	 * 비운다 (MVP-D06). 지급 주기는 수집 쪽이 계산해 둔 값 그대로다.
	 */
	private EtfDetailDistributions distributions(EtfDetailRow row, Delay delay) {
		if (row.delisted()) {
			return new EtfDetailDistributions(null, null, List.of(), null, EtfDataSource.ETFRO, false);
		}
		return new EtfDetailDistributions(row.distributionFrequency(), EtfRowValues.ratio(row.distributionRate()),
			mapper.findDistributions(row.ticker(), DISTRIBUTION_LIMIT), row.etfroAsOf(), EtfDataSource.ETFRO,
			delay.isLate(row.etfroLastSuccessDate()));
	}

	/**
	 * 사유를 아는 결측 (ADR 0027). 국내 ETF의 환헤지 여부와, 상장일부터 ETFro 기준일까지가 그 기간보다 짧아 값이 없는 기간 수익률은 해당 없음이다.
	 * 위험 수준은 확인 중(CHECKING)일 때만 담는다(목록과 같은 {@link EtfRowValues#missingReasons}). 상장폐지는 위험 영역을 비우므로 담지 않는다.
	 * 그 밖의 결측(상장일·기준일 없음 포함)은 미확인이라 담지 않는다 (MVP-D02).
	 */
	private static Map<String, MissingReason> missingReasons(EtfDetailRow row) {
		Map<String, MissingReason> reasons = new HashMap<>();
		if (row.currencyHedged() == null && Region.DOMESTIC.name().equals(row.region())) {
			reasons.put(EtfMissingKeys.CURRENCY_HEDGED, MissingReason.NOT_APPLICABLE);
		}
		if (row.delisted()) {
			return Map.copyOf(reasons);
		}
		reasons.putAll(EtfRowValues.missingReasons(row.riskLevel(), row.riskMissingReason()));
		putIfShorterThanListing(reasons, row, row.return1m(), 1, EtfMissingKeys.RETURNS_ONE_MONTH);
		putIfShorterThanListing(reasons, row, row.return3m(), 3, EtfMissingKeys.RETURNS_THREE_MONTH);
		putIfShorterThanListing(reasons, row, row.return1y(), 12, EtfMissingKeys.RETURNS_ONE_YEAR);
		putIfShorterThanListing(reasons, row, row.return2y(), 24, EtfMissingKeys.RETURNS_TWO_YEAR);
		return Map.copyOf(reasons);
	}

	/** 상장일에 기간을 더한 날이 기준일보다 뒤면 그 기간을 채우지 못했다. 월말은 짧은 달의 마지막 날로 맞춘다(1월 31일 + 1개월 = 2월 28일) */
	private static void putIfShorterThanListing(Map<String, MissingReason> reasons, EtfDetailRow row,
		BigDecimal value, int months, String key) {
		if (value == null && row.listedDate() != null && row.etfroAsOf() != null
			&& row.listedDate().plusMonths(months).isAfter(row.etfroAsOf())) {
			reasons.put(key, MissingReason.NOT_APPLICABLE);
		}
	}

	/** 테마 JSON 배열. 없거나 읽을 수 없으면 {@code null}(미확인)이다 */
	private static List<String> themes(String ticker, String json) {
		if (json == null) {
			return null;
		}
		try {
			return Arrays.stream(JSON.readValue(json, String[].class)).filter(Objects::nonNull).toList();
		} catch (RuntimeException exception) {
			log.warn("테마 JSON을 읽지 못해 미확인으로 본다: ticker={}", ticker, exception);
			return null;
		}
	}

	/** 날짜가 없으면 그 영역 값 자체가 결측이라 지연으로 보지 않는다 */
	private record Delay(TradingCalendar calendar, LocalDate expectedBaseDate) {
		boolean isLate(LocalDate date) {
			return date != null && calendar.isAtLeastTradingDaysOlder(date, expectedBaseDate, DELAY_TRADING_DAYS);
		}
	}
}
