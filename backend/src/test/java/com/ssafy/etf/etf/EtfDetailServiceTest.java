package com.ssafy.etf.etf;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.BDDMockito.*;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.stream.IntStream;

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
	@DisplayName("비용 영역은 총보수·합성총보수·거래비용을 퍼센트에서 비율로 바꿔 담고, 보수 기준일과 ETFRO를 담는다")
	void feesCarryRatiosWithFeeBaseDate() {
		given(mapper.findByTicker(TICKER)).willReturn(row().build());

		EtfDetailFees fees = service.get(TICKER).fees();

		assertThat(fees.totalFee()).isEqualByComparingTo("0.0045");
		assertThat(fees.ter()).isEqualByComparingTo("0.0052");
		assertThat(fees.tradingCost()).isEqualByComparingTo("0.0011");
		assertThat(fees.baseDate()).isEqualTo(LocalDate.parse("2026-11-30"));
		assertThat(fees.source()).isEqualTo(EtfDataSource.ETFRO);
		assertThat(fees.delayed()).isFalse();
	}

	@Test
	@DisplayName("보수 행이 없으면 비용 값과 보수 기준일이 null이고, 결측 사유를 담지 않으며(미확인) 지연도 아니다")
	void missingFeeRowIsUnknown() {
		given(mapper.findByTicker(TICKER))
			.willReturn(row().noFees().etfroLastSuccessDate(LocalDate.parse("2026-12-08")).build());

		EtfDetailResponse detail = service.get(TICKER);

		assertThat(detail.fees().totalFee()).isNull();
		assertThat(detail.fees().ter()).isNull();
		assertThat(detail.fees().tradingCost()).isNull();
		assertThat(detail.fees().baseDate()).isNull();
		assertThat(detail.fees().delayed()).isFalse();
		assertThat(detail.missingReasons()).isEmpty();
	}

	@Test
	@DisplayName("ETFro 마지막 성공 수집일이 기대 기준일보다 1거래일 이상 늦으면 비용 영역이 지연이다")
	void feesDelayedByEtfroLastSuccessDate() {
		given(mapper.findByTicker(TICKER))
			.willReturn(row().etfroLastSuccessDate(LocalDate.parse("2026-12-09")).build());

		assertThat(service.get(TICKER).fees().delayed()).isTrue();
	}

	@Test
	@DisplayName("보수 값은 있는데 보수 기준일만 없어도 ETFro 수집이 늦으면 비용 영역이 지연이다")
	void feesWithoutBaseDateAreDelayed() {
		given(mapper.findByTicker(TICKER)).willReturn(
			row().feeAsOf(null).etfroLastSuccessDate(LocalDate.parse("2026-12-09")).build());

		EtfDetailFees fees = service.get(TICKER).fees();

		assertThat(fees.baseDate()).isNull();
		assertThat(fees.delayed()).isTrue();
	}

	@Test
	@DisplayName("보수 기준일이 오래돼도 ETFro 수집이 제때면 비용 영역은 지연이 아니다")
	void oldFeeBaseDateIsNotDelayed() {
		given(mapper.findByTicker(TICKER)).willReturn(row().feeAsOf(LocalDate.parse("2026-06-30")).build());

		assertThat(service.get(TICKER).fees().delayed()).isFalse();
	}

	@Test
	@DisplayName("상장폐지 ETF의 비용 영역은 값과 보수 기준일이 모두 null이고 지연이 아니다")
	void delistedEtfHasEmptyFees() {
		given(mapper.findByTicker(TICKER)).willReturn(row().listingStatus("DELISTED")
			.etfroLastSuccessDate(LocalDate.parse("2026-11-27")).build());

		EtfDetailFees fees = service.get(TICKER).fees();

		assertThat(fees.totalFee()).isNull();
		assertThat(fees.ter()).isNull();
		assertThat(fees.tradingCost()).isNull();
		assertThat(fees.baseDate()).isNull();
		assertThat(fees.source()).isEqualTo(EtfDataSource.ETFRO);
		assertThat(fees.delayed()).isFalse();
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

	@Test
	@DisplayName("구성종목 영역은 구성 기준일(holdings_as_of)과 ETFRO 출처를 담는다")
	void holdingsCarryBaseDateAndSource() {
		given(mapper.findByTicker(TICKER)).willReturn(row().holdingsAsOf(LocalDate.parse("2026-12-04")).build());

		EtfDetailHoldings holdings = service.get(TICKER).holdings();

		assertThat(holdings.baseDate()).isEqualTo(LocalDate.parse("2026-12-04"));
		assertThat(holdings.source()).isEqualTo(EtfDataSource.ETFRO);
	}

	@Test
	@DisplayName("구성 기준일이 오래돼도 ETFro 마지막 성공 수집일이 정상이면 구성종목 영역은 지연이 아니고, 수집일이 늦으면 지연이다")
	void holdingsDelayedByEtfroLastSuccessDateNotHoldingsAsOf() {
		given(mapper.findByTicker("000001")).willReturn(row().ticker("000001")
			.holdingsAsOf(LocalDate.parse("2026-11-20")).etfroLastSuccessDate(EXPECTED).build());
		given(mapper.findByTicker("000002")).willReturn(row().ticker("000002")
			.holdingsAsOf(EXPECTED).etfroLastSuccessDate(LocalDate.parse("2026-12-09")).build());
		given(mapper.findByTicker("000003")).willReturn(row().ticker("000003")
			.holdingsAsOf(null).etfroLastSuccessDate(null).build());

		assertThat(service.get("000001").holdings().delayed()).isFalse();
		assertThat(service.get("000002").holdings().delayed()).isTrue();
		assertThat(service.get("000003").holdings().delayed()).isFalse();
	}

	@Test
	@DisplayName("상장폐지 ETF의 구성종목 영역은 목록과 기준일을 비우고 지연도 붙이지 않는다")
	void delistedHoldingsAreEmpty() {
		given(mapper.findByTicker(TICKER)).willReturn(row().listingStatus("DELISTED")
			.etfroLastSuccessDate(LocalDate.parse("2026-11-01")).build());

		EtfDetailHoldings holdings = service.get(TICKER).holdings();

		assertThat(holdings.items()).isEmpty();
		assertThat(holdings.baseDate()).isNull();
		assertThat(holdings.delayed()).isFalse();
		then(mapper).should(never()).findHoldings(anyString());
	}

	@Test
	@DisplayName("분배금 영역은 ETFro 기준일과 ETFRO, 지급 주기 코드와 DB의 지급 내역을 그대로 담는다 (MVP-D06·D07)")
	void distributionsCarryEtfroBaseDateAndSource() {
		List<EtfDistributionPayment> payments = List.of(new EtfDistributionPayment(LocalDate.parse("2026-11-28"),
			LocalDate.parse("2026-11-30"), new BigDecimal("12.5")));
		given(mapper.findByTicker(TICKER)).willReturn(row().distributionFrequency("MONTHLY").build());
		given(mapper.findDistributions(TICKER, 12)).willReturn(payments);

		EtfDetailDistributions distributions = service.get(TICKER).distributions();

		assertThat(distributions.baseDate()).isEqualTo(LocalDate.parse("2026-12-09"));
		assertThat(distributions.source()).isEqualTo(EtfDataSource.ETFRO);
		assertThat(distributions.frequency()).isEqualTo("MONTHLY");
		assertThat(distributions.payments()).isEqualTo(payments);
	}

	@Test
	@DisplayName("ETFro 마지막 성공 수집일이 기대 기준일보다 1거래일 이상 늦으면 분배금 영역이 지연이고, 같거나 없으면 지연이 아니다 (MVP-D07)")
	void distributionsDelayedByEtfroLastSuccessDate() {
		given(mapper.findByTicker("000001"))
			.willReturn(row().ticker("000001").etfroLastSuccessDate(LocalDate.parse("2026-12-09")).build());
		given(mapper.findByTicker("000002")).willReturn(row().ticker("000002").etfroLastSuccessDate(EXPECTED).build());
		given(mapper.findByTicker("000003")).willReturn(row().ticker("000003").etfroLastSuccessDate(null).build());

		assertThat(service.get("000001").distributions().delayed()).isTrue();
		assertThat(service.get("000002").distributions().delayed()).isFalse();
		assertThat(service.get("000003").distributions().delayed()).isFalse();
	}

	@Test
	@DisplayName("상장폐지 ETF의 분배금 영역은 지급 주기·내역·기준일을 비우고 DB 지급 내역을 읽지 않는다 (MVP-D01)")
	void delistedEtfHasEmptyDistributions() {
		given(mapper.findByTicker(TICKER)).willReturn(row().listingStatus("DELISTED").build());

		EtfDetailDistributions distributions = service.get(TICKER).distributions();

		assertThat(distributions.frequency()).isNull();
		assertThat(distributions.payments()).isEmpty();
		assertThat(distributions.baseDate()).isNull();
		assertThat(distributions.delayed()).isFalse();
		verify(mapper, never()).findDistributions(anyString(), anyInt());
	}

	@Test
	@DisplayName("ETF의 종가가 없으면 공개가 늦어도 가격 영역을 지연으로 보지 않는다")
	void missingClosingPriceIsNotDelayed() {
		given(mapper.findPublishedBaseDate()).willReturn(LocalDate.parse("2026-12-08"));
		given(mapper.findByTicker(TICKER)).willReturn(row().priceBaseDate(null).build());

		EtfDetailPrice price = service.get(TICKER).price();

		assertThat(price.closePrice()).isNull();
		assertThat(price.delayed()).isFalse();
	}

	@Test
	@DisplayName("상장일부터 ETFro 기준일까지가 그 기간보다 짧아 값이 없는 수익률은 결측 사유가 해당 없음이다")
	void shortListingReturnsAreNotApplicable() {
		given(mapper.findByTicker(TICKER)).willReturn(row().noReturns().listedDate(LocalDate.parse("2026-04-15"))
			.etfroAsOf(LocalDate.parse("2026-12-10")).build());

		EtfDetailResponse detail = service.get(TICKER);

		// 1개월은 상장 기간이 더 길어 미확인이고, 2년은 값이 없어도 미확인이 아니라 해당 없음이다
		assertThat(detail.missingReasons()).containsOnly(
			entry(EtfMissingKeys.RETURNS_ONE_YEAR, MissingReason.NOT_APPLICABLE),
			entry(EtfMissingKeys.RETURNS_TWO_YEAR, MissingReason.NOT_APPLICABLE));
	}

	@Test
	@DisplayName("상장 기간이 그 기간과 딱 같으면 짧은 것이 아니고, 월말 상장은 짧은 달의 마지막 날을 한 달로 센다")
	void listingBoundaryIsNotShorter() {
		given(mapper.findByTicker("000001")).willReturn(row().ticker("000001").noReturns()
			.listedDate(LocalDate.parse("2025-12-10")).etfroAsOf(LocalDate.parse("2026-12-10")).build());
		given(mapper.findByTicker("000002")).willReturn(row().ticker("000002").noReturns()
			.listedDate(LocalDate.parse("2026-01-31")).etfroAsOf(LocalDate.parse("2026-02-28")).build());

		assertThat(service.get("000001").missingReasons()).doesNotContainKey(EtfMissingKeys.RETURNS_ONE_YEAR);
		assertThat(service.get("000002").missingReasons()).doesNotContainKey(EtfMissingKeys.RETURNS_ONE_MONTH);
	}

	@Test
	@DisplayName("상장일이나 ETFro 기준일이 없으면 값이 없는 수익률은 미확인이라 사유를 담지 않는다")
	void returnsWithoutListedDateAreUnknown() {
		given(mapper.findByTicker("000001"))
			.willReturn(row().ticker("000001").noReturns().listedDate(null).build());
		given(mapper.findByTicker("000002"))
			.willReturn(row().ticker("000002").noReturns().etfroAsOf(null).build());

		assertThat(service.get("000001").missingReasons()).isEmpty();
		assertThat(service.get("000002").missingReasons()).isEmpty();
	}

	@Test
	@DisplayName("국내 ETF의 환헤지 여부는 해당 없음이고, 해외인데 모르면 미확인이다")
	void domesticCurrencyHedgeIsNotApplicable() {
		given(mapper.findByTicker("000001")).willReturn(row().ticker("000001").region("DOMESTIC", null).build());
		given(mapper.findByTicker("000002")).willReturn(row().ticker("000002").region("US", null).build());

		assertThat(service.get("000001").missingReasons())
			.containsOnly(entry(EtfMissingKeys.CURRENCY_HEDGED, MissingReason.NOT_APPLICABLE));
		assertThat(service.get("000002").missingReasons()).isEmpty();
	}

	@Test
	@DisplayName("위험 영역에 위험 수준·산출 방식·사용한 주간 수·계산 기준일·추종 배수를 그대로 담는다")
	void carriesRiskArea() {
		given(mapper.findByTicker(TICKER)).willReturn(row().risk(4, "STANDARD", 156, "2026-12-10", null)
			.yieldMultiple("2.00").build());

		EtfDetailRisk risk = service.get(TICKER).risk();

		assertThat(risk.riskLevel()).isEqualTo(4);
		assertThat(risk.method()).isEqualTo("STANDARD");
		assertThat(risk.weeksUsed()).isEqualTo(156);
		assertThat(risk.calcBaseDate()).isEqualTo(EXPECTED);
		assertThat(risk.yieldMultiple()).isEqualByComparingTo("2");
	}

	@Test
	@DisplayName("위험 수준의 결측 사유가 CHECKING이면 missingReasons.riskLevel에 담고, 사유가 없거나 다른 값이면 키를 담지 않는다")
	void checkingRiskLevelIsInMissingReasons() {
		given(mapper.findByTicker("000001"))
			.willReturn(row().ticker("000001").risk(null, null, null, "2026-12-10", "CHECKING").build());
		given(mapper.findByTicker("000002"))
			.willReturn(row().ticker("000002").risk(null, null, null, "2026-12-10", null).build());
		given(mapper.findByTicker("000003"))
			.willReturn(row().ticker("000003").risk(null, null, null, "2026-12-10", "UNKNOWN_CLASSIFICATION")
				.build());

		assertThat(service.get("000001").missingReasons())
			.containsOnly(entry(EtfMissingKeys.RISK_LEVEL, MissingReason.CHECKING));
		assertThat(service.get("000001").risk().riskLevel()).isNull();
		assertThat(service.get("000002").missingReasons()).doesNotContainKey(EtfMissingKeys.RISK_LEVEL);
		assertThat(service.get("000003").missingReasons()).doesNotContainKey(EtfMissingKeys.RISK_LEVEL);
	}

	@Test
	@DisplayName("위험 수준 행이 없으면 위험 영역 값이 모두 비고 결측 사유도 없다")
	void noRiskRowHasEmptyRiskArea() {
		given(mapper.findByTicker(TICKER)).willReturn(row().build());

		EtfDetailResponse detail = service.get(TICKER);

		assertThat(detail.risk().riskLevel()).isNull();
		assertThat(detail.risk().method()).isNull();
		assertThat(detail.risk().weeksUsed()).isNull();
		assertThat(detail.risk().calcBaseDate()).isNull();
		assertThat(detail.missingReasons()).doesNotContainKey(EtfMissingKeys.RISK_LEVEL);
	}

	@Test
	@DisplayName("상장폐지 ETF는 위험 영역 값을 모두 비우고 위험 수준 결측 사유 키도 담지 않는다")
	void delistedEtfHasNoRiskArea() {
		given(mapper.findByTicker(TICKER)).willReturn(row().listingStatus("DELISTED")
			.risk(3, "STANDARD", 156, "2026-12-10", "CHECKING").yieldMultiple("2.00").build());

		EtfDetailResponse detail = service.get(TICKER);

		assertThat(detail.risk().riskLevel()).isNull();
		assertThat(detail.risk().method()).isNull();
		assertThat(detail.risk().weeksUsed()).isNull();
		assertThat(detail.risk().calcBaseDate()).isNull();
		assertThat(detail.risk().yieldMultiple()).isNull();
		assertThat(detail.missingReasons()).doesNotContainKey(EtfMissingKeys.RISK_LEVEL);
	}

	@Test
	@DisplayName("공개 범위가 'all'이 아니면 일부 공개다 (MVP-D03)")
	void nonAllPolicyIsPartiallyDisclosed() {
		given(mapper.findByTicker(TICKER)).willReturn(row().disclosure(null, "top10").build());
		given(mapper.findHoldings(TICKER)).willReturn(stocks(10, 0));

		assertThat(service.get(TICKER).holdings().partiallyDisclosed()).isTrue();
	}

	@Test
	@DisplayName("공개 범위는 대소문자를 무시하고 'all'과 비교해 'ALL'·'All'도 전체 공개로 본다 (MVP-D03)")
	void allPolicyIgnoresCase() {
		given(mapper.findByTicker("000001")).willReturn(row().ticker("000001").disclosure(null, "all").build());
		given(mapper.findByTicker("000002")).willReturn(row().ticker("000002").disclosure(null, "ALL").build());
		given(mapper.findByTicker("000003")).willReturn(row().ticker("000003").disclosure(null, "All").build());
		given(mapper.findHoldings(anyString())).willReturn(stocks(10, 0));

		assertThat(service.get("000001").holdings().partiallyDisclosed()).isFalse();
		assertThat(service.get("000002").holdings().partiallyDisclosed()).isFalse();
		assertThat(service.get("000003").holdings().partiallyDisclosed()).isFalse();
	}

	@Test
	@DisplayName("전체 종목 수가 받은 종목 수보다 크면 공개 범위가 'all'이어도 일부 공개이고, 같거나 작으면 아니다 (MVP-D03)")
	void holdingsCountAboveReceivedIsPartiallyDisclosed() {
		given(mapper.findByTicker("000001")).willReturn(row().ticker("000001").disclosure(11, "all").build());
		given(mapper.findByTicker("000002")).willReturn(row().ticker("000002").disclosure(10, "all").build());
		given(mapper.findByTicker("000003")).willReturn(row().ticker("000003").disclosure(11, null).build());
		given(mapper.findByTicker("000004")).willReturn(row().ticker("000004").disclosure(9, null).build());
		given(mapper.findHoldings(anyString())).willReturn(stocks(10, 0));

		assertThat(service.get("000001").holdings().partiallyDisclosed()).isTrue();
		assertThat(service.get("000002").holdings().partiallyDisclosed()).isFalse();
		assertThat(service.get("000003").holdings().partiallyDisclosed()).isTrue();
		assertThat(service.get("000004").holdings().partiallyDisclosed()).isFalse();
	}

	@Test
	@DisplayName("받은 종목 수는 현금·파생 행을 빼고 센다: 종목 10행과 현금·파생 2행이면 전체 11개는 일부 공개다 (MVP-D03)")
	void receivedCountExcludesCashOrDerivative() {
		given(mapper.findByTicker(TICKER)).willReturn(row().disclosure(11, "all").build());
		given(mapper.findHoldings(TICKER)).willReturn(stocks(10, 2));

		assertThat(service.get(TICKER).holdings().partiallyDisclosed()).isTrue();
	}

	@Test
	@DisplayName("공개 범위와 전체 종목 수가 둘 다 없거나 공개 범위가 빈 문자열이면 일부 공개가 아니다 (MVP-D03)")
	void noDisclosureInfoIsNotPartiallyDisclosed() {
		given(mapper.findByTicker("000001")).willReturn(row().ticker("000001").disclosure(null, null).build());
		given(mapper.findByTicker("000002")).willReturn(row().ticker("000002").disclosure(null, "").build());
		given(mapper.findHoldings(anyString())).willReturn(stocks(10, 0));

		assertThat(service.get("000001").holdings().partiallyDisclosed()).isFalse();
		assertThat(service.get("000002").holdings().partiallyDisclosed()).isFalse();
	}

	@Test
	@DisplayName("구성종목을 받지 못했으면(행 없음) 공개 범위가 일부여도 미확인이라 일부 공개가 아니다 (MVP-D03)")
	void noHoldingsIsNotPartiallyDisclosed() {
		given(mapper.findByTicker(TICKER)).willReturn(row().disclosure(10, "top10").build());
		given(mapper.findHoldings(TICKER)).willReturn(List.of());

		assertThat(service.get(TICKER).holdings().partiallyDisclosed()).isFalse();
	}

	@Test
	@DisplayName("상장폐지 ETF는 공개 범위가 일부여도 일부 공개가 아니다 (MVP-D01)")
	void delistedIsNotPartiallyDisclosed() {
		given(mapper.findByTicker(TICKER)).willReturn(row().listingStatus("DELISTED").disclosure(30, "top10").build());

		assertThat(service.get(TICKER).holdings().partiallyDisclosed()).isFalse();
	}

	@Test
	@DisplayName("최근 12개월 분배율은 퍼센트를 비율로 바꾸고, 0은 0, 없으면 null이다 (MVP-D06)")
	void distributionRateIsRatio() {
		given(mapper.findByTicker("000001"))
			.willReturn(row().ticker("000001").distributionRate(new BigDecimal("3.45")).build());
		given(mapper.findByTicker("000002"))
			.willReturn(row().ticker("000002").distributionRate(BigDecimal.ZERO).build());
		given(mapper.findByTicker("000003")).willReturn(row().ticker("000003").distributionRate(null).build());

		assertThat(service.get("000001").distributions().rate()).isEqualByComparingTo("0.0345");
		assertThat(service.get("000002").distributions().rate()).isEqualByComparingTo("0");
		assertThat(service.get("000003").distributions().rate()).isNull();
		assertThat(service.get("000003").missingReasons()).doesNotContainKey("distributions.rate");
	}

	@Test
	@DisplayName("상장폐지 ETF는 최근 12개월 분배율이 null이다 (MVP-D01)")
	void delistedHasNoDistributionRate() {
		given(mapper.findByTicker(TICKER))
			.willReturn(row().listingStatus("DELISTED").distributionRate(new BigDecimal("3.45")).build());

		assertThat(service.get(TICKER).distributions().rate()).isNull();
	}

	@Test
	@DisplayName("위험 영역에 계산 기간 시작·끝 날짜를 그대로 담고, 상장폐지 ETF는 비운다 (MVP-D05 보충)")
	void riskCarriesCalcPeriod() {
		given(mapper.findByTicker("000001")).willReturn(row().ticker("000001")
			.risk(3, "SHORT_HISTORY", 100, "2026-12-10", null).calcPeriod("2025-01-03", "2026-12-04").build());
		given(mapper.findByTicker("000002")).willReturn(row().ticker("000002").listingStatus("DELISTED")
			.risk(3, "SHORT_HISTORY", 100, "2026-12-10", null).calcPeriod("2025-01-03", "2026-12-04").build());

		EtfDetailRisk listed = service.get("000001").risk();
		EtfDetailRisk delisted = service.get("000002").risk();

		assertThat(listed.calcPeriodStart()).isEqualTo(LocalDate.parse("2025-01-03"));
		assertThat(listed.calcPeriodEnd()).isEqualTo(LocalDate.parse("2026-12-04"));
		assertThat(delisted.calcPeriodStart()).isNull();
		assertThat(delisted.calcPeriodEnd()).isNull();
	}

	/** 순위순 종목 행 뒤에 현금·파생 행을 붙인다 */
	private static List<EtfDetailHoldingRow> stocks(int stockCount, int cashCount) {
		return IntStream.rangeClosed(1, stockCount + cashCount)
			.mapToObj(rank -> new EtfDetailHoldingRow(rank, null, "종목" + rank, BigDecimal.ONE, rank > stockCount))
			.toList();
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
		private String region = "US";
		private Boolean currencyHedged = true;
		private LocalDate listedDate = LocalDate.parse("2020-01-02");
		private LocalDate etfroAsOf = LocalDate.parse("2026-12-09");
		private LocalDate holdingsAsOf = LocalDate.parse("2026-12-09");
		private BigDecimal return1m = new BigDecimal("1");
		private BigDecimal return1y = new BigDecimal("12");
		private BigDecimal totalFee = new BigDecimal("0.45");
		private BigDecimal ter = new BigDecimal("0.52");
		private BigDecimal tradingCost = new BigDecimal("0.11");
		private LocalDate feeAsOf = LocalDate.parse("2026-11-30");

		/** 보수 행이 없어 LEFT JOIN 칼럼이 모두 비었다 */
		RowBuilder noFees() {
			totalFee = null;
			ter = null;
			tradingCost = null;
			feeAsOf = null;
			return this;
		}

		RowBuilder feeAsOf(LocalDate value) {
			feeAsOf = value;
			return this;
		}

		private String distributionFrequency = "QUARTERLY";
		private Integer riskLevel;
		private String riskMethod;
		private Integer riskWeeksUsed;
		private LocalDate riskCalcBaseDate;
		private String riskMissingReason;
		private BigDecimal yieldMultiple;
		private LocalDate calcPeriodStart;
		private LocalDate calcPeriodEnd;
		private Integer holdingsCount;
		private String holdingsDisclosurePolicy;
		private BigDecimal distributionRate;

		RowBuilder calcPeriod(String start, String end) {
			calcPeriodStart = LocalDate.parse(start);
			calcPeriodEnd = LocalDate.parse(end);
			return this;
		}

		RowBuilder disclosure(Integer count, String policy) {
			holdingsCount = count;
			holdingsDisclosurePolicy = policy;
			return this;
		}

		RowBuilder distributionRate(BigDecimal value) {
			distributionRate = value;
			return this;
		}

		RowBuilder risk(Integer level, String method, Integer weeksUsed, String calcBaseDate, String missingReason) {
			riskLevel = level;
			riskMethod = method;
			riskWeeksUsed = weeksUsed;
			riskCalcBaseDate = LocalDate.parse(calcBaseDate);
			riskMissingReason = missingReason;
			return this;
		}

		RowBuilder yieldMultiple(String value) {
			yieldMultiple = new BigDecimal(value);
			return this;
		}

		RowBuilder region(String value, Boolean hedged) {
			region = value;
			currencyHedged = hedged;
			return this;
		}

		RowBuilder listedDate(LocalDate value) {
			listedDate = value;
			return this;
		}

		RowBuilder etfroAsOf(LocalDate value) {
			etfroAsOf = value;
			return this;
		}

		RowBuilder distributionFrequency(String value) {
			distributionFrequency = value;
			return this;
		}

		RowBuilder noReturns() {
			return1m = null;
			return1y = null;
			return this;
		}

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

		RowBuilder holdingsAsOf(LocalDate value) {
			holdingsAsOf = value;
			return this;
		}

		RowBuilder etfroLastSuccessDate(LocalDate value) {
			etfroLastSuccessDate = value;
			return this;
		}

		EtfDetailRow build() {
			return new EtfDetailRow(ticker, "테스트ETF", "테스트운용", indexNameKrx, indexNameEtfro, "STOCK", region,
				themes, currencyHedged, listedDate, listingStatus, delistedOn, priceBaseDate == null ? null : 10000L,
				new BigDecimal("1.23"), 500_000_000L, priceBaseDate, stale, return1m, new BigDecimal("3"), return1y,
				null, etfroAsOf, etfroLastSuccessDate, holdingsAsOf, holdingsCount, holdingsDisclosurePolicy,
				distributionFrequency, distributionRate, riskLevel, riskMethod, riskWeeksUsed, calcPeriodStart,
				calcPeriodEnd, riskCalcBaseDate, riskMissingReason, yieldMultiple, totalFee, ter, tradingCost, feeAsOf);
		}
	}
}
