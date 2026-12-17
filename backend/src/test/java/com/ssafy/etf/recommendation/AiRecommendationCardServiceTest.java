package com.ssafy.etf.recommendation;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import com.ssafy.etf.datacollect.DistributionFrequency;
import com.ssafy.etf.datacollect.TradingCalendar;
import com.ssafy.etf.datacollect.TradingCalendarService;
import com.ssafy.etf.etf.EtfSearchMatch;
import com.ssafy.etf.etf.EtfSearchResult;
import com.ssafy.etf.etf.EtfSearchService;
import com.ssafy.etf.etf.EtfSearchTarget;
import com.ssafy.etf.etf.SearchCondition;
import com.ssafy.etf.etf.SearchConditionKey;
import com.ssafy.etf.etf.SearchIntent;
import com.ssafy.etf.etf.SearchInterpretationResponse;
import com.ssafy.etf.etf.SearchKeyword;
import com.ssafy.etf.etf.SearchMatchType;
import com.ssafy.etf.global.exception.BusinessException;
import com.ssafy.etf.global.exception.CommonErrorCode;
import com.ssafy.etf.interestetf.InterestEtfMapper;

/**
 * AI 추천 카드 (MVP-L03~L06, Issue #175·#212). 후보·관심 ETF·테스트 결과·유사도·휴장일은 대역으로 넣는다. 휴장일은 가짜다.
 */
class AiRecommendationCardServiceTest {

	private static final long MEMBER_ID = 1L;
	/** 2026-12-11(금) 14:00 KST. 기대 기준일은 2026-12-10(목)이다 */
	private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-12-11T05:00:00Z"), ZoneOffset.UTC);
	private static final LocalDate EXPECTED = LocalDate.parse("2026-12-10");

	/** S·M·I, 관심 분야 AI·기술, 위험 한도 2. 조건은 위험 수준 4~6, 시장대표, 월·분기 분배, AI·기술 테마 네 개다 */
	private static final RecommendationRiskProfile PROFILE = new RecommendationRiskProfile("S", "M", "I", "3년+",
		"AI·기술", 2);

	private AiRecommendationCardMapper cardMapper;
	private InterestEtfMapper interestEtfMapper;
	private RecommendationRiskProfileService riskProfileService;
	private SimilarityScoreService similarityScoreService;
	private TradingCalendarService tradingCalendarService;
	private AiRecommendationCardService service;

	private final List<AiRecommendationCardCandidate> candidates = new ArrayList<>();
	private final List<AiRecommendationCardHolding> holdings = new ArrayList<>();

	@BeforeEach
	void setUp() {
		cardMapper = mock(AiRecommendationCardMapper.class);
		interestEtfMapper = mock(InterestEtfMapper.class);
		riskProfileService = mock(RecommendationRiskProfileService.class);
		similarityScoreService = mock(SimilarityScoreService.class);
		tradingCalendarService = mock(TradingCalendarService.class);
		when(tradingCalendarService.calendar()).thenReturn(new TradingCalendar(List.of()));
		when(cardMapper.findCandidates()).thenReturn(candidates);
		when(cardMapper.findHoldings(any())).thenReturn(holdings);
		when(interestEtfMapper.findTickers(MEMBER_ID)).thenReturn(List.of());
		when(riskProfileService.forMember(MEMBER_ID)).thenReturn(Optional.of(PROFILE));
		when(similarityScoreService.calculate(eq(MEMBER_ID), any())).thenReturn(SimilarityScores.noInterestEtf());
		service = new AiRecommendationCardService(cardMapper, interestEtfMapper, riskProfileService,
			similarityScoreService, tradingCalendarService, CLOCK);
	}

	@Test
	@DisplayName("필터를 통과한 후보 중 추천 점수 상위 3개를 점수순으로 보여 준다")
	void showsTopThreeByRecommendationScore() {
		candidates.add(etf("000001").riskLevel(4).build()); // 4/4
		candidates.add(etf("000002").riskLevel(3).build()); // 3/4
		candidates.add(etf("000003").riskLevel(3).distribution(DistributionFrequency.ANNUAL).build()); // 2/4
		// 1/4
		candidates.add(etf("000004").riskLevel(3).distribution(DistributionFrequency.ANNUAL).themes("[]").build());
		candidates.add(etf("000005").riskLevel(5).themes("[]").build()); // 3/4, 순자산총액이 커서 000002보다 앞

		AiRecommendationCardResponse card = service.forMember(MEMBER_ID, null);

		assertThat(card.hasRecommendationFactor()).isTrue();
		assertThat(card.items()).extracting(AiRecommendationCardItem::ticker)
			.containsExactly("000001", "000005", "000002");
	}

	@Test
	@DisplayName("후보가 3개 미만이면 있는 만큼 보여 준다")
	void showsFewerWhenCandidatesAreFew() {
		candidates.add(etf("000001").build());
		candidates.add(etf("000002").build());

		assertThat(service.forMember(MEMBER_ID, null).items()).hasSize(2);
	}

	@Test
	@DisplayName("이미 관심 등록한 ETF 자체는 카드에 나오지 않는다")
	void excludesInterestEtfItself() {
		candidates.add(etf("000001").build());
		candidates.add(etf("000002").build());
		when(interestEtfMapper.findTickers(MEMBER_ID)).thenReturn(List.of("000001"));

		AiRecommendationCardResponse card = service.forMember(MEMBER_ID, null);

		assertThat(card.items()).extracting(AiRecommendationCardItem::ticker).containsExactly("000002");
		verify(similarityScoreService).calculate(MEMBER_ID, List.of("000002"));
	}

	@Test
	@DisplayName("관심 ETF와 비슷하거나 서로 같은 기초지수인 ETF도 점수가 높으면 함께 나온다")
	void keepsEtfsOfSameIndex() {
		candidates.add(etf("000001").build());
		candidates.add(etf("000002").build());
		candidates.add(etf("000003").riskLevel(3).themes("[]").build());
		when(interestEtfMapper.findTickers(MEMBER_ID)).thenReturn(List.of("000009"));
		// 같은 구성종목이라 관심 ETF와 유사도가 같다. 동점이면 순자산총액이 큰 쪽이 앞선다
		when(similarityScoreService.calculate(eq(MEMBER_ID), any())).thenReturn(reflected(Map.of("000001", "0.99",
			"000002", "0.99", "000003", "0.10")));

		assertThat(service.forMember(MEMBER_ID, null).items()).extracting(AiRecommendationCardItem::ticker)
			.containsExactly("000002", "000001", "000003");
	}

	@ParameterizedTest(name = "{0}")
	@CsvSource(delimiter = '|', value = {
		"위험 수준 없음(확인 중 포함)|riskLevel",
		"총보수 없음|totalFee",
		"위험 한도 초과|overRiskLimit",
		"단기 자금용|shortTermCash",
		"단기 자금용 미확인|shortTermCashUnknown",
		"레버리지|leverage",
		"인버스|inverse",
		"추종 배수 미확인|yieldMultipleUnknown",
		"ETFro 수집 성공 없음|etfroNever",
		"가격 기준일이 5거래일 전|priceStale",
		"가격은 최신이고 ETFro만 6거래일 전|etfroStale"})
	@DisplayName("카드 필수값이 비거나 카드 안전 필터에 걸리면 점수가 높아도 카드에 나오지 않는다")
	void excludesBySafetyFilter(String reason, String kind) {
		CandidateBuilder excluded = etf("000001");
		switch (kind) {
			case "riskLevel" -> excluded.riskLevel(null);
			case "totalFee" -> excluded.totalFee(null);
			case "overRiskLimit" -> excluded.riskLevel(1);
			case "shortTermCash" -> excluded.shortTermCash(true);
			case "shortTermCashUnknown" -> excluded.shortTermCash(null);
			case "leverage" -> excluded.yieldMultiple("2");
			case "inverse" -> excluded.yieldMultiple("-1");
			case "yieldMultipleUnknown" -> excluded.yieldMultiple(null);
			case "etfroNever" -> excluded.etfroLastSuccessDate(null);
			case "priceStale" -> excluded.priceBaseDate(LocalDate.parse("2026-12-03"));
			case "etfroStale" -> excluded.etfroLastSuccessDate(LocalDate.parse("2026-12-02"));
			default -> throw new IllegalArgumentException(kind);
		}
		candidates.add(excluded.build());
		candidates.add(etf("000002").riskLevel(3).themes("[]").build());

		assertThat(service.forMember(MEMBER_ID, null).items()).extracting(AiRecommendationCardItem::ticker)
			.as(reason)
			.containsExactly("000002");
	}

	@Test
	@DisplayName("위험 수준이 위험 한도와 같거나 안전하고 데이터가 4거래일 전이면 카드에 나온다")
	void keepsWithinLimitAndFourTradingDaysOld() {
		candidates.add(etf("000001").riskLevel(2).priceBaseDate(LocalDate.parse("2026-12-04")).build());

		assertThat(service.forMember(MEMBER_ID, null).items()).extracting(AiRecommendationCardItem::ticker)
			.containsExactly("000001");
	}

	@Test
	@DisplayName("휴장일 바로 뒤에도 휴장일을 빼고 5거래일이 지나지 않은 ETF는 카드에 남는다")
	void keepsEtfNotYetFiveTradingDaysOldAfterHoliday() {
		// 2026-12-07(월)을 가짜 휴장일로 둔다. 12-03(목) ~ 기대 기준일 12-10(목)은 평일로 5일이지만 4거래일이다
		when(tradingCalendarService.calendar()).thenReturn(new TradingCalendar(List.of(LocalDate.parse("2026-12-07"))));
		candidates.add(etf("000001").priceBaseDate(LocalDate.parse("2026-12-03")).build());

		assertThat(service.forMember(MEMBER_ID, null).items()).extracting(AiRecommendationCardItem::ticker)
			.containsExactly("000001");
	}

	@Test
	@DisplayName("모든 후보가 빠지면 카드 항목이 비고 테스트 안내 대상도 아니다")
	void emptyWhenAllExcluded() {
		candidates.add(etf("000001").yieldMultiple("2").build());

		AiRecommendationCardResponse card = service.forMember(MEMBER_ID, null);

		assertThat(card.hasRecommendationFactor()).isTrue();
		assertThat(card.items()).isEmpty();
	}

	@Test
	@DisplayName("테스트 결과 없이 관심 ETF만 있는 회원은 위험 한도 필터 없이 나머지 필터만 적용한다")
	void interestOnlyMemberSkipsRiskLimit() {
		when(riskProfileService.forMember(MEMBER_ID)).thenReturn(Optional.empty());
		when(interestEtfMapper.findTickers(MEMBER_ID)).thenReturn(List.of("000009"));
		when(similarityScoreService.calculate(eq(MEMBER_ID), any())).thenReturn(reflected(Map.of("000001", "0.90",
			"000002", "0.80")));
		candidates.add(etf("000001").riskLevel(1).build());
		candidates.add(etf("000002").riskLevel(1).shortTermCash(true).build());

		AiRecommendationCardResponse card = service.forMember(MEMBER_ID, null);

		assertThat(card.hasRiskProfile()).isFalse();
		assertThat(card.interestEtfStatus()).isEqualTo(SimilarityStatus.REFLECTED);
		assertThat(card.items()).extracting(AiRecommendationCardItem::ticker).containsExactly("000001");
	}

	@Test
	@DisplayName("관심 ETF가 반영 대기이고 테스트 결과가 있으면 성향 점수로 카드를 보여 주고 반영 대기를 알린다")
	void pendingInterestWithProfileUsesProfileScore() {
		when(interestEtfMapper.findTickers(MEMBER_ID)).thenReturn(List.of("000009"));
		when(similarityScoreService.calculate(eq(MEMBER_ID), any())).thenReturn(SimilarityScores.interestEtfPending());
		candidates.add(etf("000001").riskLevel(3).themes("[]").build());
		candidates.add(etf("000002").build());

		AiRecommendationCardResponse card = service.forMember(MEMBER_ID, null);

		assertThat(card.interestEtfStatus()).isEqualTo(SimilarityStatus.INTEREST_ETF_PENDING);
		assertThat(card.hasRiskProfile()).isTrue();
		assertThat(card.items()).extracting(AiRecommendationCardItem::ticker).containsExactly("000002", "000001");
	}

	@Test
	@DisplayName("관심 ETF가 반영 대기이고 테스트 결과가 없으면 ETF 대신 테스트 안내다")
	void pendingInterestWithoutProfileShowsTestGuide() {
		when(riskProfileService.forMember(MEMBER_ID)).thenReturn(Optional.empty());
		when(interestEtfMapper.findTickers(MEMBER_ID)).thenReturn(List.of("000009"));
		when(similarityScoreService.calculate(eq(MEMBER_ID), any())).thenReturn(SimilarityScores.interestEtfPending());
		candidates.add(etf("000001").build());

		AiRecommendationCardResponse card = service.forMember(MEMBER_ID, null);

		assertThat(card.hasRecommendationFactor()).isFalse();
		assertThat(card.interestEtfStatus()).isEqualTo(SimilarityStatus.INTEREST_ETF_PENDING);
		assertThat(card.items()).isEmpty();
	}

	@Test
	@DisplayName("추천 요소가 없는 회원은 ETF 대신 테스트 안내다")
	void memberWithoutFactorShowsTestGuide() {
		when(riskProfileService.forMember(MEMBER_ID)).thenReturn(Optional.empty());
		candidates.add(etf("000001").build());

		AiRecommendationCardResponse card = service.forMember(MEMBER_ID, null);

		assertThat(card.hasRecommendationFactor()).isFalse();
		assertThat(card.items()).isEmpty();
	}

	@Test
	@DisplayName("비회원은 요청의 테스트 결과로 카드를 받고, 관심 ETF는 읽지 않는다")
	void guestUsesRequestValues() {
		when(riskProfileService.forGuest("S-M-I", "3년+", "AI·기술")).thenReturn(Optional.of(PROFILE));
		candidates.add(etf("000001").build());
		candidates.add(etf("000002").riskLevel(1).build());

		AiRecommendationCardResponse card = service.forGuest("S-M-I", "3년+", "AI·기술", null);

		assertThat(card.hasRiskProfile()).isTrue();
		assertThat(card.interestEtfStatus()).isEqualTo(SimilarityStatus.NO_INTEREST_ETF);
		assertThat(card.items()).extracting(AiRecommendationCardItem::ticker).containsExactly("000001");
		verifyNoInteractions(interestEtfMapper, similarityScoreService);
	}

	@Test
	@DisplayName("결과가 없는 비회원은 ETF 대신 테스트 안내이고 후보를 읽지 않는다")
	void guestWithoutResultShowsTestGuide() {
		when(riskProfileService.forGuest(null, null, null)).thenReturn(Optional.empty());

		AiRecommendationCardResponse card = service.forGuest(null, null, null, null);

		assertThat(card.hasRecommendationFactor()).isFalse();
		assertThat(card.items()).isEmpty();
		verifyNoInteractions(cardMapper);
	}

	@Test
	@DisplayName("카드 항목은 총보수를 비율로, 데이터 기준일을 카드 데이터 기준일로, 상위 구성종목을 3개까지 담는다")
	void mapsCardItem() {
		candidates.add(etf("000001").totalFee("0.050000")
			.priceBaseDate(EXPECTED)
			.etfroLastSuccessDate(LocalDate.parse("2026-12-09"))
			.build());
		candidates.add(etf("000002").riskLevel(3).themes("[]").assetClass(null).region(null).build());
		holdings.add(new AiRecommendationCardHolding("000001", "구성A"));
		holdings.add(new AiRecommendationCardHolding("000001", "구성B"));
		holdings.add(new AiRecommendationCardHolding("000001", "구성C"));
		holdings.add(new AiRecommendationCardHolding("000001", "구성D"));

		List<AiRecommendationCardItem> items = service.forMember(MEMBER_ID, null).items();

		AiRecommendationCardItem first = items.get(0);
		assertThat(first.totalFee()).isEqualByComparingTo("0.0005");
		assertThat(first.riskLevel()).isEqualTo(4);
		assertThat(first.assetClass()).isEqualTo("STOCK");
		assertThat(first.region()).isEqualTo("DOMESTIC");
		assertThat(first.dataBaseDate()).isEqualTo(LocalDate.parse("2026-12-09"));
		assertThat(first.topHoldings()).containsExactly("구성A", "구성B", "구성C");
		assertThat(first.missingReasons()).isEmpty();
		AiRecommendationCardItem second = items.get(1);
		assertThat(second.assetClass()).isNull();
		assertThat(second.region()).isNull();
		assertThat(second.topHoldings()).isEmpty();
		verify(cardMapper).findHoldings(List.of("000001", "000002"));
	}

	@Test
	@DisplayName("종목코드가 비거나 겹치는 후보는 하나만 남긴다")
	void dropsNullAndDuplicateTickers() {
		candidates.add(etf(null).build());
		candidates.add(etf("000001").build());
		candidates.add(etf("000001").build());

		assertThat(service.forMember(MEMBER_ID, null).items()).extracting(AiRecommendationCardItem::ticker)
			.containsExactly("000001");
	}

	@Test
	@DisplayName("테스트 결과 후보는 성향 점수 상위 3개를 점수순으로 준다")
	void testResultShowsTopThreeByProfileScore() {
		givenTestResult();
		candidates.add(etf("000001").riskLevel(4).build()); // 4/4
		candidates.add(etf("000002").riskLevel(3).build()); // 3/4
		candidates.add(etf("000003").riskLevel(3).distribution(DistributionFrequency.ANNUAL).build()); // 2/4
		candidates.add(etf("000005").riskLevel(5).themes("[]").build()); // 3/4, 순자산총액이 커서 000002보다 앞

		TestResultEtfCandidatesResponse response = service.forTestResult("S-M-I", "3년+", "AI·기술");

		assertThat(response.items()).extracting(AiRecommendationCardItem::ticker)
			.containsExactly("000001", "000005", "000002");
	}

	@Test
	@DisplayName("테스트 결과 후보는 관심 ETF와 유사도를 읽지 않아 관심 등록한 ETF도 나온다")
	void testResultIgnoresInterestEtf() {
		givenTestResult();
		when(interestEtfMapper.findTickers(anyLong())).thenReturn(List.of("000001"));
		candidates.add(etf("000001").build());

		TestResultEtfCandidatesResponse response = service.forTestResult("S-M-I", "3년+", "AI·기술");

		assertThat(response.items()).extracting(AiRecommendationCardItem::ticker).containsExactly("000001");
		verifyNoInteractions(interestEtfMapper, similarityScoreService);
	}

	@Test
	@DisplayName("테스트 결과 후보도 카드 필수값·카드 안전 필터에 걸리면 점수가 높아도 빠진다")
	void testResultAppliesCardSafetyFilter() {
		givenTestResult();
		candidates.add(etf("000001").riskLevel(1).build()); // 위험 한도 2 초과
		candidates.add(etf("000002").yieldMultiple("2").build()); // 레버리지
		candidates.add(etf("000003").yieldMultiple("-1").build()); // 인버스
		candidates.add(etf("000004").shortTermCash(true).build()); // 단기 자금용
		candidates.add(etf("000005").priceBaseDate(EXPECTED.minusDays(7)).build()); // 5거래일 이상 오래됨
		candidates.add(etf("000006").totalFee(null).build()); // 총보수 없음
		candidates.add(etf("000007").riskLevel(3).build());

		TestResultEtfCandidatesResponse response = service.forTestResult("S-M-I", "3년+", "AI·기술");

		assertThat(response.items()).extracting(AiRecommendationCardItem::ticker).containsExactly("000007");
	}

	@Test
	@DisplayName("테스트 결과 후보가 3개 미만이면 있는 만큼, 없으면 빈 목록이다")
	void testResultShowsFewerOrNone() {
		givenTestResult();
		candidates.add(etf("000001").build());
		candidates.add(etf("000002").build());

		assertThat(service.forTestResult("S-M-I", "3년+", "AI·기술").items()).hasSize(2);

		candidates.clear();
		assertThat(service.forTestResult("S-M-I", "3년+", "AI·기술").items()).isEmpty();
	}

	@Test
	@DisplayName("테스트 결과 후보는 점수가 같으면 순자산총액 큰 순, 그다음 종목코드 순이다")
	void testResultBreaksTies() {
		givenTestResult();
		candidates.add(etf("000002").netAssets(100L).build());
		candidates.add(etf("000001").netAssets(100L).build());
		candidates.add(etf("000003").netAssets(500L).build());

		assertThat(service.forTestResult("S-M-I", "3년+", "AI·기술").items())
			.extracting(AiRecommendationCardItem::ticker)
			.containsExactly("000003", "000001", "000002");
	}

	@Test
	@DisplayName("테스트 결과 값을 하나도 보내지 않으면 INVALID_INPUT이고 후보를 읽지 않는다")
	void testResultRequiresValues() {
		when(riskProfileService.forGuest(null, null, null)).thenReturn(Optional.empty());

		assertThatThrownBy(() -> service.forTestResult(null, null, null))
			.isInstanceOfSatisfying(BusinessException.class,
				exception -> assertThat(exception.getErrorCode()).isEqualTo(CommonErrorCode.INVALID_INPUT));
		verifyNoInteractions(cardMapper);
	}

	private void givenTestResult() {
		when(riskProfileService.forGuest("S-M-I", "3년+", "AI·기술")).thenReturn(Optional.of(PROFILE));
	}

	@Test
	@DisplayName("추천 입력을 저장하지 않는다(읽기만 한다)")
	void doesNotStoreInput() {
		when(riskProfileService.forGuest("S-M-I", "3년+", "AI·기술")).thenReturn(Optional.of(PROFILE));
		candidates.add(etf("000001").build());

		service.forGuest("S-M-I", "3년+", "AI·기술", null);

		verify(cardMapper).findCandidates();
		verify(cardMapper).findHoldings(any());
		verifyNoMoreInteractions(cardMapper);
		verify(riskProfileService).forGuest("S-M-I", "3년+", "AI·기술");
		verifyNoMoreInteractions(riskProfileService);
	}

	@Test
	@DisplayName("검색 중에는 종목명·종목코드가 검색어에 맞는 ETF만 카드에 나온다")
	void searchKeepsOnlyMatchingEtfs() {
		candidates.add(etf("000001").name("KODEX 200").build());
		candidates.add(etf("000002").name("TIGER 미국S&P500").build());
		candidates.add(etf("069500").name("KODEX 코스닥150").build());
		candidates.add(etf("102110").name("TIGER 200").build());

		assertThat(service.forMember(MEMBER_ID, keyword("ＫＯＤＥＸ　２００")).items())
			.extracting(AiRecommendationCardItem::ticker)
			.containsExactly("000001");
		assertThat(service.forMember(MEMBER_ID, keyword("0695")).items()).extracting(AiRecommendationCardItem::ticker)
			.containsExactly("069500");
	}

	@Test
	@DisplayName("검색 중에도 검색어에 맞는 후보를 추천 점수순으로 정렬해 상위 3개만 보여 준다")
	void searchRanksMatchingByRecommendationScore() {
		candidates.add(etf("000001").name("KODEX AI").riskLevel(3).themes("[]").build()); // 2/4
		candidates.add(etf("000002").name("KODEX AI반도체").build()); // 4/4
		candidates.add(etf("000003").name("KODEX AI전력").riskLevel(3).build()); // 3/4
		candidates.add(etf("000004").name("KODEX AI테크").riskLevel(3).build()); // 3/4, 순자산총액이 커서 앞
		candidates.add(etf("000005").name("TIGER 200").build()); // 4/4지만 검색어에 맞지 않음

		assertThat(service.forMember(MEMBER_ID, keyword("kodex ai")).items())
			.extracting(AiRecommendationCardItem::ticker)
			.containsExactly("000002", "000004", "000003");
	}

	@Test
	@DisplayName("검색 중에도 이미 관심 등록한 ETF 자체는 빠지고, 같은 기초지수인 ETF는 빠지지 않는다")
	void searchExcludesInterestEtfItselfButKeepsSameIndex() {
		candidates.add(etf("000001").name("KODEX 200").build());
		candidates.add(etf("000002").name("KODEX 200TR").build());
		when(interestEtfMapper.findTickers(MEMBER_ID)).thenReturn(List.of("000001"));

		AiRecommendationCardResponse card = service.forMember(MEMBER_ID, keyword("KODEX 200"));

		assertThat(card.items()).extracting(AiRecommendationCardItem::ticker).containsExactly("000002");
		verify(similarityScoreService).calculate(MEMBER_ID, List.of("000002"));
	}

	@ParameterizedTest(name = "{0}")
	@CsvSource(delimiter = '|', value = {
		"위험 수준 없음|riskLevel",
		"총보수 없음|totalFee",
		"위험 한도 초과|overRiskLimit",
		"단기 자금용|shortTermCash",
		"레버리지|leverage",
		"인버스|inverse",
		"단기 자금용 미확인|shortTermCashUnknown",
		"추종 배수 미확인|yieldMultipleUnknown",
		"가격 기준일이 5거래일 전|priceStale"})
	@DisplayName("검색 중에도 카드 필수값이 비거나 카드 안전 필터에 걸리면 검색어에 맞아도 나오지 않는다")
	void searchAppliesSafetyFilter(String reason, String kind) {
		CandidateBuilder excluded = etf("000001").name("KODEX 레버리지");
		switch (kind) {
			case "riskLevel" -> excluded.riskLevel(null);
			case "totalFee" -> excluded.totalFee(null);
			case "overRiskLimit" -> excluded.riskLevel(1);
			case "shortTermCash" -> excluded.shortTermCash(true);
			case "leverage" -> excluded.yieldMultiple("2");
			case "inverse" -> excluded.yieldMultiple("-1");
			case "shortTermCashUnknown" -> excluded.shortTermCash(null);
			case "yieldMultipleUnknown" -> excluded.yieldMultiple(null);
			case "priceStale" -> excluded.priceBaseDate(LocalDate.parse("2026-12-03"));
			default -> throw new IllegalArgumentException(kind);
		}
		candidates.add(excluded.build());
		candidates.add(etf("000002").name("KODEX 200").riskLevel(3).themes("[]").build());

		assertThat(service.forMember(MEMBER_ID, keyword("KODEX")).items()).extracting(AiRecommendationCardItem::ticker)
			.as(reason)
			.containsExactly("000002");
	}

	@Test
	@DisplayName("검색 중 남은 후보가 1~2개면 있는 만큼만 보여 준다")
	void searchShowsFewerWhenMatchingAreFew() {
		candidates.add(etf("000001").name("KODEX 200").build());
		candidates.add(etf("000002").name("KODEX 200TR").build());
		candidates.add(etf("000003").name("TIGER 미국S&P500").build());

		assertThat(service.forMember(MEMBER_ID, keyword("kodex")).items()).hasSize(2);
	}

	@Test
	@DisplayName("검색 중 남은 후보가 없으면 카드 항목이 비고 테스트 안내 대상도 아니다")
	void searchEmptyWhenNothingMatches() {
		candidates.add(etf("000001").name("KODEX 200").build());

		AiRecommendationCardResponse card = service.forMember(MEMBER_ID, keyword("없는검색어"));

		assertThat(card.hasRecommendationFactor()).isTrue();
		assertThat(card.items()).isEmpty();
	}

	@Test
	@DisplayName("추천 요소가 없으면 검색 중에도 ETF 대신 테스트 안내다")
	void searchWithoutFactorShowsTestGuide() {
		when(riskProfileService.forMember(MEMBER_ID)).thenReturn(Optional.empty());
		candidates.add(etf("000001").name("KODEX 200").build());

		AiRecommendationCardResponse card = service.forMember(MEMBER_ID, keyword("KODEX"));

		assertThat(card.hasRecommendationFactor()).isFalse();
		assertThat(card.items()).isEmpty();
	}

	@Test
	@DisplayName("자연어 검색으로 좁혀진 집합 안에서 추천 점수로만 고르고, 정렬 조건(관련도순 자리)은 카드 순위에 쓰지 않는다 (MVP-L10)")
	void semanticSearchRanksByRecommendationScoreOnly() {
		candidates.add(etf("000001").riskLevel(3).themes("[]").build()); // 2/4
		candidates.add(etf("000002").build()); // 4/4
		candidates.add(etf("000003").riskLevel(3).build()); // 3/4
		candidates.add(etf("000004").build()); // 4/4지만 좁혀진 집합 밖

		assertThat(service.forMember(MEMBER_ID, semantic("000001", "000003", "000002")).items())
			.extracting(AiRecommendationCardItem::ticker)
			.containsExactly("000002", "000003", "000001");
	}

	@Test
	@DisplayName("자연어 검색으로 좁혀진 ETF가 모두 카드 안전 필터에 걸리면(예: 레버리지) 카드가 없다")
	void semanticSearchAllFilteredShowsNoCard() {
		candidates.add(etf("000001").yieldMultiple("2").build());
		candidates.add(etf("000002").yieldMultiple("-1").build());
		candidates.add(etf("000003").build());

		AiRecommendationCardResponse card = service.forMember(MEMBER_ID, semantic("000001", "000002"));

		assertThat(card.hasRecommendationFactor()).isTrue();
		assertThat(card.items()).isEmpty();
	}

	@Test
	@DisplayName("자연어 검색의 searchIntent가 OTHER면(좁히지 않는 결과) 검색어가 없을 때와 같은 카드다")
	void otherIntentIsSameAsNoKeyword() {
		candidates.add(etf("000001").build());
		candidates.add(etf("000002").riskLevel(3).build());
		EtfSearchResult other = new EtfSearchResult(null,
			new SearchInterpretationResponse(SearchIntent.OTHER, List.of(), false, "k"));

		assertThat(service.forMember(MEMBER_ID, other).items()).extracting(AiRecommendationCardItem::ticker)
			.containsExactlyElementsOf(service.forMember(MEMBER_ID, null).items().stream()
				.map(AiRecommendationCardItem::ticker).toList());
	}

	@Test
	@DisplayName("비회원도 요청의 테스트 결과로 검색어에 맞는 ETF 안에서 카드를 받는다")
	void guestSearchUsesRequestValues() {
		when(riskProfileService.forGuest("S-M-I", "3년+", "AI·기술")).thenReturn(Optional.of(PROFILE));
		candidates.add(etf("000001").name("KODEX 200").build());
		candidates.add(etf("000002").name("TIGER 200").build());

		AiRecommendationCardResponse card = service.forGuest("S-M-I", "3년+", "AI·기술", keyword("tiger"));

		assertThat(card.hasRiskProfile()).isTrue();
		assertThat(card.items()).extracting(AiRecommendationCardItem::ticker).containsExactly("000002");
	}

	/** 지금 후보의 종목명·종목코드로 한 종목 검색 결과 */
	private EtfSearchResult keyword(String raw) {
		List<EtfSearchTarget> targets = candidates.stream().map(candidate -> {
			EtfSearchTarget target = new EtfSearchTarget();
			target.setTicker(candidate.ticker());
			target.setName(candidate.name());
			return target;
		}).toList();
		return new EtfSearchResult(EtfSearchService.matchNames(targets, SearchKeyword.from(raw).orElseThrow()), null);
	}

	private static EtfSearchResult semantic(String... tickers) {
		List<EtfSearchMatch> matches = new ArrayList<>();
		for (int rank = 0; rank < tickers.length; rank++) {
			matches.add(new EtfSearchMatch(tickers[rank], SearchMatchType.SEMANTIC, rank));
		}
		return new EtfSearchResult(matches, new SearchInterpretationResponse(SearchIntent.ETF_SEARCH,
			List.of(new SearchCondition(SearchConditionKey.DISTRIBUTION_RATE, null)), false, "k"));
	}

	private static SimilarityScores reflected(Map<String, String> values) {
		Map<String, SimilarityScore> scores = new HashMap<>();
		values.forEach((ticker, value) -> scores.put(ticker, new SimilarityScore(new BigDecimal(value))));
		return new SimilarityScores(SimilarityStatus.REFLECTED, scores);
	}

	/** 기본값은 성향 4/4를 받고 모든 필터를 통과하는 ETF다 */
	private static CandidateBuilder etf(String ticker) {
		return new CandidateBuilder(ticker);
	}

	private static final class CandidateBuilder {
		private final String ticker;
		private String name;
		private String assetClass = "STOCK";
		private String region = "DOMESTIC";
		private String themes = "[\"AI·기술\"]";
		private Boolean shortTermCash = false;
		private BigDecimal yieldMultiple = BigDecimal.ONE;
		private DistributionFrequency distribution = DistributionFrequency.MONTHLY;
		private Integer riskLevel = 4;
		private BigDecimal totalFee = new BigDecimal("0.150000");
		private Long netAssets;
		private LocalDate priceBaseDate = EXPECTED;
		private LocalDate etfroLastSuccessDate = EXPECTED;

		CandidateBuilder(String ticker) {
			this.ticker = ticker;
			this.name = "테스트ETF" + ticker;
			// 동점이면 종목코드가 작은 쪽이 앞서지 않도록 종목코드가 클수록 순자산총액이 크게 둔다
			this.netAssets = ticker == null ? null : Long.parseLong(ticker) * 100;
		}

		CandidateBuilder name(String value) {
			name = value;
			return this;
		}

		CandidateBuilder assetClass(String value) {
			assetClass = value;
			return this;
		}

		CandidateBuilder region(String value) {
			region = value;
			return this;
		}

		CandidateBuilder themes(String value) {
			themes = value;
			return this;
		}

		CandidateBuilder shortTermCash(Boolean value) {
			shortTermCash = value;
			return this;
		}

		CandidateBuilder yieldMultiple(String value) {
			yieldMultiple = value == null ? null : new BigDecimal(value);
			return this;
		}

		CandidateBuilder distribution(DistributionFrequency value) {
			distribution = value;
			return this;
		}

		CandidateBuilder riskLevel(Integer value) {
			riskLevel = value;
			return this;
		}

		CandidateBuilder totalFee(String value) {
			totalFee = value == null ? null : new BigDecimal(value);
			return this;
		}

		CandidateBuilder netAssets(Long value) {
			netAssets = value;
			return this;
		}

		CandidateBuilder priceBaseDate(LocalDate value) {
			priceBaseDate = value;
			return this;
		}

		CandidateBuilder etfroLastSuccessDate(LocalDate value) {
			etfroLastSuccessDate = value;
			return this;
		}

		AiRecommendationCardCandidate build() {
			return new AiRecommendationCardCandidate(ticker, name, assetClass, region, themes, true,
				shortTermCash, yieldMultiple, distribution, riskLevel, totalFee, netAssets, priceBaseDate,
				etfroLastSuccessDate);
		}
	}
}
