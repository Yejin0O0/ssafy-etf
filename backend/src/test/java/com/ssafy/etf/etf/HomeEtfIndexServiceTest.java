package com.ssafy.etf.etf;

import static com.ssafy.etf.etf.HomeIndex.*;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.BDDMockito.*;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * 홈 캐러셀 세트 계산 (MVP-H02, ADR 0034, docs/data/home-index.md).
 */
class HomeEtfIndexServiceTest {

	/** 2026-12-08 00:00 KST. 세트: 커버드콜 → 리츠 → 국내 대표지수 → 미국 대표지수 → 반도체 → AI·기술 */
	private static final Instant DEC_8_KST_MIDNIGHT = Instant.parse("2026-12-07T15:00:00Z");

	private HomeEtfIndexMapper mapper;

	@BeforeEach
	void setUp() {
		mapper = mock(HomeEtfIndexMapper.class);
		given(mapper.findCandidates(any(), anyInt())).willReturn(List.of());
	}

	@Test
	@DisplayName("UTC Clock이어도 KST 날짜로 세트를 정한다: 한국 자정 직전은 전날, 자정부터는 다음 날이다")
	void usesKstDateOnUtcClock() {
		HomeEtfIndexResponse beforeMidnight = serviceAt(Instant.parse("2026-12-07T14:59:59Z")).today();
		HomeEtfIndexResponse atMidnight = serviceAt(Instant.parse("2026-12-07T15:00:00Z")).today();

		assertThat(beforeMidnight.baseDate()).isEqualTo(LocalDate.parse("2026-12-07"));
		assertThat(atMidnight.baseDate()).isEqualTo(LocalDate.parse("2026-12-08"));
		assertThat(homeIndexes(atMidnight))
			.containsExactly(COVERED_CALL, REITS, DOMESTIC_MARKET, US_MARKET, SEMICONDUCTOR, AI_TECH);
	}

	@Test
	@DisplayName("KST 아침 9시(UTC 자정)를 지나도 세트가 바뀌지 않는다")
	void doesNotChangeAtKstNine() {
		HomeEtfIndexResponse before = serviceAt(Instant.parse("2026-12-07T23:59:59Z")).today();
		HomeEtfIndexResponse after = serviceAt(Instant.parse("2026-12-08T00:00:00Z")).today();

		assertThat(after.baseDate()).isEqualTo(before.baseDate()).isEqualTo(LocalDate.parse("2026-12-08"));
		assertThat(homeIndexes(after)).isEqualTo(homeIndexes(before));
	}

	@Test
	@DisplayName("Clock이 같으면 몇 번을 불러도 같은 응답이다")
	void isDeterministic() {
		given(mapper.findCandidates(eq(SEMICONDUCTOR), anyInt())).willReturn(List.of(candidate("091160")));
		HomeEtfIndexService service = serviceAt(DEC_8_KST_MIDNIGHT);
		HomeEtfIndexResponse first = service.today();

		for (int count = 0; count < 10; count++) {
			assertThat(service.today()).isEqualTo(first);
		}
	}

	@Test
	@DisplayName("카드마다 그 홈 INDEX의 순자산총액 1위 ETF를 담는다")
	void picksTopCandidatePerCard() {
		given(mapper.findCandidates(eq(SEMICONDUCTOR), anyInt()))
			.willReturn(List.of(candidate("091160"), candidate("091170")));

		HomeEtfIndexItem semiconductor = itemOf(serviceAt(DEC_8_KST_MIDNIGHT).today(), SEMICONDUCTOR);

		assertThat(semiconductor.ticker()).isEqualTo("091160");
		assertThat(semiconductor.name()).isEqualTo("이름091160");
		assertThat(semiconductor.assetClass()).isEqualTo("STOCK");
		assertThat(semiconductor.region()).isEqualTo("DOMESTIC");
		assertThat(semiconductor.missingReasons()).isEmpty();
	}

	@Test
	@DisplayName("매칭되는 ETF가 없는 홈 INDEX도 자리를 지켜 6장이고, 그 자리는 대표 없음(ticker 등이 null)이다")
	void keepsSixCardsWhenNoCandidate() {
		HomeEtfIndexResponse response = serviceAt(DEC_8_KST_MIDNIGHT).today();

		assertThat(response.items()).hasSize(6);
		HomeEtfIndexItem reits = itemOf(response, REITS);
		assertThat(reits.ticker()).isNull();
		assertThat(reits.name()).isNull();
		assertThat(reits.assetClass()).isNull();
		assertThat(reits.region()).isNull();
		assertThat(reits.missingReasons()).isEmpty();
	}

	@Test
	@DisplayName("앞 카드가 쓴 ETF는 뒤 카드에서 순자산총액 다음 순위로 넘긴다 (커버드콜이 반도체보다 앞인 날)")
	void laterCardTakesNextRank() {
		// 2026-12-08: 커버드콜(1번 카드)이 반도체(5번 카드)보다 앞이다
		given(mapper.findCandidates(eq(COVERED_CALL), anyInt())).willReturn(List.of(candidate("SHARED")));
		given(mapper.findCandidates(eq(SEMICONDUCTOR), anyInt()))
			.willReturn(List.of(candidate("SHARED"), candidate("SECOND")));

		HomeEtfIndexResponse response = serviceAt(DEC_8_KST_MIDNIGHT).today();

		assertThat(itemOf(response, COVERED_CALL).ticker()).isEqualTo("SHARED");
		assertThat(itemOf(response, SEMICONDUCTOR).ticker()).isEqualTo("SECOND");
	}

	@Test
	@DisplayName("카드 순서가 반대인 날은 반도체가 먼저 쓰고 커버드콜이 다음 순위로 넘어간다")
	void cardOrderDecidesNotTableOrder() {
		// 2026-01-09 KST(Day-of-year 9, 9 mod 8 = 1): 미국 대표지수 → 반도체 → AI·기술 → 2차전지 → 국내 채권 → 커버드콜
		given(mapper.findCandidates(eq(COVERED_CALL), anyInt()))
			.willReturn(List.of(candidate("SHARED"), candidate("SECOND")));
		given(mapper.findCandidates(eq(SEMICONDUCTOR), anyInt())).willReturn(List.of(candidate("SHARED")));

		HomeEtfIndexResponse response = serviceAt(Instant.parse("2026-01-08T15:00:00Z")).today();

		assertThat(homeIndexes(response))
			.containsExactly(US_MARKET, SEMICONDUCTOR, AI_TECH, SECONDARY_BATTERY, DOMESTIC_BOND, COVERED_CALL);
		assertThat(itemOf(response, SEMICONDUCTOR).ticker()).isEqualTo("SHARED");
		assertThat(itemOf(response, COVERED_CALL).ticker()).isEqualTo("SECOND");
	}

	@Test
	@DisplayName("다음 순위가 없으면 그 카드는 대표 없음이다")
	void noNextRankMeansNoRepresentative() {
		given(mapper.findCandidates(eq(COVERED_CALL), anyInt())).willReturn(List.of(candidate("SHARED")));
		given(mapper.findCandidates(eq(SEMICONDUCTOR), anyInt())).willReturn(List.of(candidate("SHARED")));

		assertThat(itemOf(serviceAt(DEC_8_KST_MIDNIGHT).today(), SEMICONDUCTOR).ticker()).isNull();
	}

	@Test
	@DisplayName("앞 카드 다섯 장이 모두 겹쳐도 고를 수 있게 후보를 6개까지 읽는다")
	void readsEnoughCandidates() {
		serviceAt(DEC_8_KST_MIDNIGHT).today();

		then(mapper).should(times(6)).findCandidates(any(), eq(6));
	}

	private HomeEtfIndexService serviceAt(Instant now) {
		return new HomeEtfIndexService(mapper, Clock.fixed(now, ZoneOffset.UTC));
	}

	private static List<HomeIndex> homeIndexes(HomeEtfIndexResponse response) {
		return response.items().stream().map(HomeEtfIndexItem::homeIndex).toList();
	}

	private static HomeEtfIndexItem itemOf(HomeEtfIndexResponse response, HomeIndex homeIndex) {
		return response.items().stream().filter(item -> item.homeIndex() == homeIndex).findFirst().orElseThrow();
	}

	private static HomeEtfIndexCandidate candidate(String ticker) {
		HomeEtfIndexCandidate candidate = new HomeEtfIndexCandidate();
		candidate.setTicker(ticker);
		candidate.setName("이름" + ticker);
		candidate.setAssetClass("STOCK");
		candidate.setRegion("DOMESTIC");
		return candidate;
	}

}
