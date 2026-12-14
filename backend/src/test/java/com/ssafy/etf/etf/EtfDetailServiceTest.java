package com.ssafy.etf.etf;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.BDDMockito.*;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.ssafy.etf.datacollect.TradingCalendar;
import com.ssafy.etf.datacollect.TradingCalendarService;
import com.ssafy.etf.global.exception.BusinessException;

/**
 * ETF 상세 조회 (MVP-D01·D02·D07, Issue #228). 시각은 2026-12-11(금) 14:00 KST로 고정해 기대 기준일이 12월 10일이다.
 */
class EtfDetailServiceTest {

	private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-12-11T05:00:00Z"), ZoneOffset.UTC);
	private static final LocalDate EXPECTED = LocalDate.parse("2026-12-10");
	private static final String TICKER = "000000";

	private EtfDetailMapper mapper;
	private EtfDetailService service;

	@BeforeEach
	void setUp() {
		mapper = mock(EtfDetailMapper.class);
		TradingCalendarService calendarService = mock(TradingCalendarService.class);
		given(calendarService.calendar()).willReturn(new TradingCalendar(List.of()));
		given(mapper.findPublishedBaseDate()).willReturn(EXPECTED);
		service = new EtfDetailService(mapper, calendarService, CLOCK);
	}

	@Test
	@DisplayName("상장 ETF의 기본 정보·분류·종가·기간 수익률을 담고, 퍼센트는 비율로 바꾼다")
	void returnsBasicInfoWithRatios() {
		given(mapper.findByTicker(TICKER)).willReturn(row().build());

		EtfDetailResponse detail = service.get(TICKER);

		assertThat(detail.ticker()).isEqualTo(TICKER);
		assertThat(detail.name()).isEqualTo("테스트ETF");
		assertThat(detail.issuer()).isEqualTo("테스트운용");
		assertThat(detail.assetClass()).isEqualTo("STOCK");
		assertThat(detail.region()).isEqualTo("US");
		assertThat(detail.themes()).containsExactly("반도체");
		assertThat(detail.currencyHedged()).isTrue();
		assertThat(detail.listedDate()).isEqualTo(LocalDate.parse("2020-01-02"));
		assertThat(detail.listingStatus()).isEqualTo("LISTED");
		assertThat(detail.delistedOn()).isNull();
		assertThat(detail.price().closePrice()).isEqualTo(10000L);
		assertThat(detail.price().changeRate()).isEqualByComparingTo("0.0123");
		assertThat(detail.price().netAssets()).isEqualTo(500_000_000L);
		assertThat(detail.price().stale()).isFalse();
		assertThat(detail.returns().oneMonth()).isEqualByComparingTo("0.01");
		assertThat(detail.returns().threeMonth()).isEqualByComparingTo("0.03");
		assertThat(detail.returns().oneYear()).isEqualByComparingTo("0.12");
		assertThat(detail.returns().twoYear()).isNull();
		assertThat(detail.missingReasons()).isEmpty();
	}

	@Test
	@DisplayName("기초지수는 KRX 지수명을 먼저 쓰고, 없으면 ETFro 지수명, 둘 다 없으면 null이다")
	void picksIndexNameKrxThenEtfro() {
		given(mapper.findByTicker("000001")).willReturn(row().ticker("000001").indexNameKrx("KRX지수").build());
		given(mapper.findByTicker("000002")).willReturn(row().ticker("000002").indexNameKrx(null).build());
		given(mapper.findByTicker("000003"))
			.willReturn(row().ticker("000003").indexNameKrx(null).indexNameEtfro(null).build());

		assertThat(service.get("000001").indexName()).isEqualTo("KRX지수");
		assertThat(service.get("000002").indexName()).isEqualTo("ETFro지수");
		assertThat(service.get("000003").indexName()).isNull();
	}

	@Test
	@DisplayName("테마를 읽을 수 없으면 null(미확인)이고, 걸린 테마가 없으면 빈 배열이다")
	void readsThemes() {
		given(mapper.findByTicker("000001")).willReturn(row().ticker("000001").themes("[]").build());
		given(mapper.findByTicker("000002")).willReturn(row().ticker("000002").themes(null).build());

		assertThat(service.get("000001").themes()).isEmpty();
		assertThat(service.get("000002").themes()).isNull();
	}

	@Test
	@DisplayName("가격 영역은 그 ETF의 가격 기준일과 KRX, 수익률 영역은 ETFro 기준일과 ETFRO를 담는다")
	void carriesBaseDateAndSourcePerArea() {
		given(mapper.findByTicker(TICKER)).willReturn(row().build());

		EtfDetailResponse detail = service.get(TICKER);

		assertThat(detail.price().baseDate()).isEqualTo(EXPECTED);
		assertThat(detail.price().source()).isEqualTo(EtfDataSource.KRX);
		assertThat(detail.returns().baseDate()).isEqualTo(LocalDate.parse("2026-12-09"));
		assertThat(detail.returns().source()).isEqualTo(EtfDataSource.ETFRO);
	}

	@Test
	@DisplayName("종가 미갱신이면 stale이고 등락률은 null이다")
	void staleClosingPriceHasNoChangeRate() {
		given(mapper.findByTicker(TICKER))
			.willReturn(row().stale(true).priceBaseDate(LocalDate.parse("2026-12-07")).build());

		EtfDetailPrice price = service.get(TICKER).price();

		assertThat(price.stale()).isTrue();
		assertThat(price.changeRate()).isNull();
		assertThat(price.closePrice()).isEqualTo(10000L);
		assertThat(price.baseDate()).isEqualTo(LocalDate.parse("2026-12-07"));
	}

	@Test
	@DisplayName("없는 종목코드면 ETF_NOT_FOUND다")
	void unknownTickerIsNotFound() {
		given(mapper.findByTicker("999999")).willReturn(null);

		assertThatThrownBy(() -> service.get("999999"))
			.isInstanceOfSatisfying(BusinessException.class,
				e -> assertThat(e.getErrorCode()).isEqualTo(EtfErrorCode.ETF_NOT_FOUND));
	}

	@Test
	@DisplayName("상장폐지 ETF는 폐지일과 마지막 종가·날짜만 담고, 등락률·순자산·수익률 영역은 비우며 종가 미갱신·지연도 붙이지 않는다")
	void delistedEtfShowsOnlyLastClosingPrice() {
		given(mapper.findPublishedBaseDate()).willReturn(LocalDate.parse("2026-12-01"));
		given(mapper.findByTicker(TICKER)).willReturn(row().listingStatus("DELISTED")
			.delistedOn(LocalDate.parse("2026-11-30")).stale(true).priceBaseDate(LocalDate.parse("2026-11-27"))
			.build());

		EtfDetailResponse detail = service.get(TICKER);

		assertThat(detail.listingStatus()).isEqualTo("DELISTED");
		assertThat(detail.delistedOn()).isEqualTo(LocalDate.parse("2026-11-30"));
		assertThat(detail.price().closePrice()).isEqualTo(10000L);
		assertThat(detail.price().baseDate()).isEqualTo(LocalDate.parse("2026-11-27"));
		assertThat(detail.price().changeRate()).isNull();
		assertThat(detail.price().netAssets()).isNull();
		assertThat(detail.price().stale()).isFalse();
		assertThat(detail.price().delayed()).isFalse();
		assertThat(detail.returns().oneMonth()).isNull();
		assertThat(detail.returns().threeMonth()).isNull();
		assertThat(detail.returns().oneYear()).isNull();
		assertThat(detail.returns().twoYear()).isNull();
		assertThat(detail.returns().baseDate()).isNull();
		assertThat(detail.returns().delayed()).isFalse();
	}

	@Test
	@DisplayName("공개 기준일이 기대 기준일보다 1거래일 이상 늦으면 가격 영역이 지연이다")
	void priceIsDelayedWhenPublishedBaseDateIsLate() {
		given(mapper.findPublishedBaseDate()).willReturn(LocalDate.parse("2026-12-08"));
		given(mapper.findByTicker(TICKER)).willReturn(row().priceBaseDate(LocalDate.parse("2026-12-08")).build());

		assertThat(service.get(TICKER).price().delayed()).isTrue();
	}

	@Test
	@DisplayName("공개 기준일이 기대 기준일과 같으면 가격 영역은 지연이 아니다")
	void priceIsNotDelayedWhenPublishedOnTime() {
		given(mapper.findByTicker(TICKER)).willReturn(row().build());

		assertThat(service.get(TICKER).price().delayed()).isFalse();
	}

	@Test
	@DisplayName("공개가 늦어도 그 ETF의 가격 기준일이 공개 기준일보다 오래되면 지연 대신 종가 미갱신만 붙는다")
	void staleWinsOverDelayed() {
		// 기대 기준일 12월 10일, 공개 기준일 12월 8일, 가격 기준일 12월 7일 (Issue #228 예시)
		given(mapper.findPublishedBaseDate()).willReturn(LocalDate.parse("2026-12-08"));
		given(mapper.findByTicker(TICKER))
			.willReturn(row().stale(true).priceBaseDate(LocalDate.parse("2026-12-07")).build());

		EtfDetailPrice price = service.get(TICKER).price();

		assertThat(price.stale()).isTrue();
		assertThat(price.delayed()).isFalse();
	}

	@Test
	@DisplayName("ETFro 마지막 성공 수집일이 기대 기준일보다 1거래일 이상 늦으면 수익률 영역이 지연이고, 같거나 없으면 지연이 아니다")
	void returnsDelayedByEtfroLastSuccessDate() {
		given(mapper.findByTicker("000001"))
			.willReturn(row().ticker("000001").etfroLastSuccessDate(LocalDate.parse("2026-12-09")).build());
		given(mapper.findByTicker("000002")).willReturn(row().ticker("000002").etfroLastSuccessDate(EXPECTED).build());
		given(mapper.findByTicker("000003")).willReturn(row().ticker("000003").etfroLastSuccessDate(null).build());

		assertThat(service.get("000001").returns().delayed()).isTrue();
		assertThat(service.get("000002").returns().delayed()).isFalse();
		assertThat(service.get("000003").returns().delayed()).isFalse();
	}

	private static RowBuilder row() {
		return new RowBuilder();
	}

	/** 기본값은 기대 기준일에 공개된 정상 상장 ETF다 */
	private static final class RowBuilder {
		private String ticker = TICKER;
		private String indexNameKrx = null;
		private String indexNameEtfro = "ETFro지수";
		private String themes = "[\"반도체\"]";
		private String listingStatus = "LISTED";
		private LocalDate delistedOn;
		private LocalDate priceBaseDate = EXPECTED;
		private boolean stale;
		private LocalDate etfroLastSuccessDate = EXPECTED;

		RowBuilder ticker(String value) {
			ticker = value;
			return this;
		}

		RowBuilder indexNameKrx(String value) {
			indexNameKrx = value;
			return this;
		}

		RowBuilder indexNameEtfro(String value) {
			indexNameEtfro = value;
			return this;
		}

		RowBuilder themes(String value) {
			themes = value;
			return this;
		}

		RowBuilder listingStatus(String value) {
			listingStatus = value;
			return this;
		}

		RowBuilder delistedOn(LocalDate value) {
			delistedOn = value;
			return this;
		}

		RowBuilder priceBaseDate(LocalDate value) {
			priceBaseDate = value;
			return this;
		}

		RowBuilder stale(boolean value) {
			stale = value;
			return this;
		}

		RowBuilder etfroLastSuccessDate(LocalDate value) {
			etfroLastSuccessDate = value;
			return this;
		}

		EtfDetailRow build() {
			return new EtfDetailRow(ticker, "테스트ETF", "테스트운용", indexNameKrx, indexNameEtfro, "STOCK", "US", themes,
				true, LocalDate.parse("2020-01-02"), listingStatus, delistedOn, 10000L, new BigDecimal("1.23"),
				500_000_000L, priceBaseDate, stale, new BigDecimal("1"), new BigDecimal("3"), new BigDecimal("12"),
				null, LocalDate.parse("2026-12-09"), etfroLastSuccessDate);
		}
	}
}
