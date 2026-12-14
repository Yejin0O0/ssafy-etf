package com.ssafy.etf.etf;

import java.time.Clock;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.ssafy.etf.datacollect.TradingCalendar;
import com.ssafy.etf.datacollect.TradingCalendarService;
import com.ssafy.etf.global.exception.BusinessException;

import tools.jackson.databind.json.JsonMapper;

/**
 * ETF 상세 조회 (MVP-D01·D02·D07). 지연은 영역마다 서버가 판단한다: 가격은 공개 기준일, 수익률은 그 종목의 ETFro 마지막 성공 수집일을
 * 기대 기준일과 비교한다.
 */
@Service
public class EtfDetailService {

	private static final Logger log = LoggerFactory.getLogger(EtfDetailService.class);
	private static final JsonMapper JSON = JsonMapper.builder().build();
	/** 기대 기준일보다 이만큼 이상 늦으면 지연이다 (MVP-D07) */
	private static final int DELAY_TRADING_DAYS = 1;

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
			returns(row, delay), Map.of());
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
		// 종가 미갱신이면 '지연' 대신 '종가 미갱신'만 표시한다 (MVP-D07)
		boolean delayed = !stale && delay.isLate(publishedBaseDate);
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
