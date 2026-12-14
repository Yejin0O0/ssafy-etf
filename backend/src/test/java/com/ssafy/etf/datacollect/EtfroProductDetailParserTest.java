package com.ssafy.etf.datacollect;

import static org.assertj.core.api.Assertions.*;

import java.math.BigDecimal;
import java.time.LocalDate;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.ssafy.etf.datacollect.EtfroProductDetail.Holding;
import com.ssafy.etf.datacollect.EtfroProductDetail.ListShape;
import com.ssafy.etf.datacollect.EtfroProductDetail.TopHolding;

/**
 * ETFro 응답에서 보수·구성종목·분배금을 읽는다 (Issue #216). 응답은 가짜 값이다.
 */
class EtfroProductDetailParserTest {

	private static EtfroProductDetail parse(String body) {
		return EtfroProductDetailParser.parse(EtfroProductParser.readTree(body));
	}

	@Test
	@DisplayName("보수는 원본 퍼센트 그대로 읽고 세부 항목은 이름과 값으로 읽는다. 0은 0, 없는 값은 null이다")
	void readsFees() {
		EtfroProductDetail detail = parse("""
			{"code": "900001", "as_of": 20261211, "fees_pct": {"ter": 0.5, "ter_excluding_other_costs": 0,
				"components": {"운용보수": 0.03, "판매보수": null}}}
			""");

		assertThat(detail.code()).isEqualTo("900001");
		assertThat(detail.asOf()).isEqualTo(LocalDate.of(2026, 12, 11));
		assertThat(detail.fee().ter()).isEqualByComparingTo("0.5");
		assertThat(detail.fee().totalFee()).isEqualByComparingTo("0");
		assertThat(detail.fee().tradingCost()).isNull();
		assertThat(detail.fee().components()).containsEntry("운용보수", new BigDecimal("0.030000"))
			.containsEntry("판매보수", null);
	}

	@Test
	@DisplayName("보수 필드가 없으면 보수 값이 모두 null이다")
	void readsMissingFeesAsNull() {
		EtfroProductDetail detail = parse("{\"code\": \"900001\"}");

		assertThat(detail.fee().totalFee()).isNull();
		assertThat(detail.fee().ter()).isNull();
		assertThat(detail.fee().components()).isNull();
	}

	@Test
	@DisplayName("구성종목 배열이 빈 배열이면 EMPTY, 필드가 없으면 MISSING이고 둘 다 행이 없다")
	void distinguishesEmptyAndMissingHoldings() {
		EtfroProductDetail empty = parse("{\"holdings\": {\"items\": [], \"top\": []}}");
		EtfroProductDetail missing = parse("{\"holdings\": {}}");
		EtfroProductDetail noHoldings = parse("{}");

		assertThat(empty.itemsShape()).isEqualTo(ListShape.EMPTY);
		assertThat(empty.topShape()).isEqualTo(ListShape.EMPTY);
		assertThat(missing.itemsShape()).isEqualTo(ListShape.MISSING);
		assertThat(noHoldings.topShape()).isEqualTo(ListShape.MISSING);
		assertThat(empty.holdings()).isEmpty();
		assertThat(missing.topHoldings()).isEmpty();
	}

	@Test
	@DisplayName("전체 구성종목은 순위·이름·코드·비중·평가금액·1CU당 수량을 읽고, 코드가 없는 행은 현금·파생 행이다")
	void readsHoldings() {
		EtfroProductDetail detail = parse("""
			{"holdings": {"as_of": 20261211, "items": [
				{"rank": 1, "name": "가짜전자", "name_ko": "가짜전자", "symbol": "A900100", "code": "900100",
					"weight_pct": 25.1234567, "evaluation_price": 1000.555, "unit1_cu_stocks": 12.5, "market": "KOSPI"},
				{"rank": 2, "name": "가짜이차", "code": "900200", "weight_pct": 1},
				{"rank": 3, "name": "원화 예치", "code": ""}]}}
			""");

		assertThat(detail.itemsShape()).isEqualTo(ListShape.PRESENT);
		assertThat(detail.holdingsAsOf()).isEqualTo(LocalDate.of(2026, 12, 11));
		Holding first = detail.holdings().get(0);
		assertThat(first.rank()).isEqualTo(1);
		assertThat(first.symbol()).isEqualTo("A900100");
		assertThat(first.weight()).isEqualByComparingTo("25.123457");
		assertThat(first.evaluationAmount()).isEqualByComparingTo("1000.56");
		assertThat(first.unitPerCu()).isEqualByComparingTo("12.5");
		assertThat(first.cashOrDerivative()).isFalse();
		assertThat(detail.holdings().get(1).cashOrDerivative()).isFalse();
		assertThat(detail.holdings().get(2).cashOrDerivative()).isTrue();
		assertThat(detail.holdings().get(2).code()).isNull();
	}

	@Test
	@DisplayName("순위가 있어도 종목코드가 비었거나 없는 행은 현금·파생 행이다")
	void treatsHoldingWithoutCodeAsCashOrDerivative() {
		EtfroProductDetail detail = parse("""
			{"holdings": {"items": [{"rank": 1, "name": "가짜A", "code": ""}, {"rank": 2, "name": "가짜B"}]}}
			""");

		assertThat(detail.holdings()).extracting(Holding::cashOrDerivative).containsExactly(true, true);
	}

	@Test
	@DisplayName("순위·종목코드가 있어도 이름에 '현금'이나 '설정현금액'이 든 행은 현금·파생 행이다")
	void treatsCashNamedHoldingAsCashOrDerivative() {
		EtfroProductDetail detail = parse("""
			{"holdings": {"items": [{"rank": 1, "name": "가짜 원화현금", "code": "900301"},
				{"rank": 2, "name": "가짜 설정현금액", "code": "900302"}]}}
			""");

		assertThat(detail.holdings()).extracting(Holding::cashOrDerivative).containsExactly(true, true);
	}

	@Test
	@DisplayName("순위·종목코드가 있고 이름에 '선물'만 든 행은 상장 ETF·ETN이라 현금·파생 행이 아니다")
	void keepsRankedFuturesNamedHoldingAsStock() {
		EtfroProductDetail detail = parse("""
			{"holdings": {"items": [{"rank": 1, "name": "테스트 국채선물 ETF", "code": "900401"}]}}
			""");

		assertThat(detail.holdings()).extracting(Holding::cashOrDerivative).containsExactly(false);
	}

	@Test
	@DisplayName("순위가 없는 구성종목 행은 순위가 있는 행 뒤에 원래 순서대로 붙고 이름·종목코드와 관계없이 현금·파생 행이 된다")
	void appendsUnrankedHoldingsAfterRankedOnes() {
		EtfroProductDetail detail = parse("""
			{"holdings": {"items": [
				{"rank": 1, "name": "가짜A", "code": "900101"},
				{"rank": null, "name": "가짜B", "code": "900102"},
				{"rank": 2, "name": "가짜C", "code": "900103"},
				{"name": "가짜D", "code": "900104"}]}}
			""");

		assertThat(detail.holdings()).extracting(Holding::name, Holding::rank, Holding::cashOrDerivative)
			.containsExactly(tuple("가짜A", 1, false), tuple("가짜C", 2, false), tuple("가짜B", 3, true),
				tuple("가짜D", 4, true));
	}

	@Test
	@DisplayName("ETFro 순위가 겹치면 모든 행의 순위를 원래 순서로 매긴다")
	void numbersHoldingsInOrderWhenRanksRepeat() {
		EtfroProductDetail detail = parse("""
			{"holdings": {"items": [{"rank": 1, "name": "가짜A"}, {"rank": 1, "name": "가짜B"}]}}
			""");

		assertThat(detail.holdings()).extracting(Holding::rank).containsExactly(1, 2);
	}

	@Test
	@DisplayName("ETFro 순위가 겹쳐도 순위 없는 행은 순위 있는 행 뒤에 붙는다")
	void appendsUnrankedHoldingsAfterRankedOnesWhenRanksRepeat() {
		EtfroProductDetail detail = parse("""
			{"holdings": {"items": [{"name": "가짜U"}, {"rank": 1, "name": "가짜A", "code": "900101"},
				{"rank": 1, "name": "가짜B", "code": "900102"}]}}
			""");

		assertThat(detail.holdings()).extracting(Holding::name, Holding::rank, Holding::cashOrDerivative)
			.containsExactly(tuple("가짜A", 1, false), tuple("가짜B", 2, false), tuple("가짜U", 3, true));
	}

	@Test
	@DisplayName("상위 10종목은 순위가 있는 행만 순위 순으로 최대 10개다")
	void readsTopHoldingsWithRankOnly() {
		StringBuilder rows = new StringBuilder("{\"rank\": null, \"name\": \"순위 없음\"}");
		for (int rank = 11; rank >= 1; rank--) {
			rows.append(", {\"rank\": ").append(rank).append(", \"name\": \"가짜").append(rank)
				.append("\", \"code\": \"9001").append(rank < 10 ? "0" + rank : rank)
				.append("\", \"weight_pct\": 1.5}");
		}
		EtfroProductDetail detail = parse("{\"holdings\": {\"top\": [" + rows + "]}}");

		assertThat(detail.topHoldings()).hasSize(10);
		assertThat(detail.topHoldings()).extracting(TopHolding::rank).containsExactly(1, 2, 3, 4, 5, 6, 7, 8, 9, 10);
		assertThat(detail.topHoldings().get(0).weight()).isEqualByComparingTo("1.5");
	}

	@Test
	@DisplayName("분배금은 지급기준일·실지급일·주당 분배금을 읽고, 지급기준일이 없거나 겹치는 행은 뺀다")
	void readsDistributions() {
		EtfroProductDetail detail = parse("""
			{"distributions": {"recent": [
				{"payment_ymd": "20261130", "actual_ymd": "20261202", "distribution": 120},
				{"payment_ymd": "", "distribution": 50},
				{"payment_ymd": "20261130", "distribution": 999},
				{"payment_ymd": "20260831", "actual_ymd": null, "distribution": 0}]}}
			""");

		assertThat(detail.distributions()).extracting(d -> d.recordDate(), d -> d.payDate())
			.containsExactly(tuple(LocalDate.of(2026, 11, 30), LocalDate.of(2026, 12, 2)),
				tuple(LocalDate.of(2026, 8, 31), null));
		assertThat(detail.distributions().get(0).amountPerShare()).isEqualByComparingTo("120");
		assertThat(detail.distributions().get(1).amountPerShare()).isEqualByComparingTo("0");
	}
}
