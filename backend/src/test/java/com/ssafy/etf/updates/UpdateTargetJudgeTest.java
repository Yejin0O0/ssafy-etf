package com.ssafy.etf.updates;

import static org.assertj.core.api.Assertions.*;

import java.math.BigDecimal;
import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * 대상 기업 후보 판정 (UPD-07 보충 '대상 기업', Issue #346). 값은 모두 가짜다.
 */
class UpdateTargetJudgeTest {

	private static final Set<String> ETF_TICKERS = Set.of("A00010", "069500");

	@Test
	@DisplayName("한 ETF 안 비중이 5% 이상인 기업만 후보이고 4.9%는 후보가 아니다")
	void fivePercentBoundary() {
		List<UpdateHoldingRow> rows = List.of(row("E1", "100000", "코스피", "5.0"),
			row("E1", "200000", "코스피", "4.9"));

		assertThat(UpdateTargetJudge.candidates(rows, ETF_TICKERS)).containsExactly(kr("100000"));
	}

	@Test
	@DisplayName("본주 3%와 우선주 2.5%를 담으면 본주 코드로 합쳐 대상 후보다")
	void preferredShareJoinsCommon() {
		List<UpdateHoldingRow> rows = List.of(row("E1", "300000", "코스피", "3.0"),
			row("E1", "300005", "코스피", "2.5"));

		assertThat(UpdateTargetJudge.candidates(rows, ETF_TICKERS)).containsExactly(kr("300000"));
	}

	@Test
	@DisplayName("비중은 ETF마다 따로 본다. 두 ETF에 3%씩 담겨도 후보가 아니다")
	void weightsAreNotSummedAcrossEtfs() {
		List<UpdateHoldingRow> rows = List.of(row("E1", "400000", "코스피", "3.0"),
			row("E2", "400000", "코스피", "3.0"));

		assertThat(UpdateTargetJudge.candidates(rows, ETF_TICKERS)).isEmpty();
	}

	@Test
	@DisplayName("ETF가 담은 국내 ETF, ISIN만 있는 미국 종목, 미국 밖 해외 기업은 후보가 아니다")
	void excludedRows() {
		List<UpdateHoldingRow> rows = List.of(row("E1", "069500", "코스피", "10.0"),
			row("E1", "US0000000001", "해외", "10.0"),
			row("E1", "7203", "해외(일본)", "10.0"),
			row("E1", null, "코스피", "10.0"));

		assertThat(UpdateTargetJudge.candidates(rows, ETF_TICKERS)).isEmpty();
	}

	@Test
	@DisplayName("미국 거래소 티커의 '.'은 '-'로 바꿔 BRK.B는 BRK-B로 잇는다")
	void usTickerDotBecomesDash() {
		List<UpdateHoldingRow> rows = List.of(row("E1", "BRK.B", "해외(뉴욕)", "6.0"),
			row("E1", "AAA", "해외(나스닥)", "5.0"),
			row("E1", "BBB", "해외(미국 기타)", "7.0"));

		assertThat(UpdateTargetJudge.candidates(rows, ETF_TICKERS)).containsExactlyInAnyOrder(us("BRK-B"),
			us("AAA"), us("BBB"));
	}

	@Test
	@DisplayName("비중이 비어 있는 행은 0으로 보지 않고 합에서 뺀다")
	void nullWeightIsIgnored() {
		List<UpdateHoldingRow> rows = List.of(row("E1", "500000", "코스피", null),
			row("E1", "500000", "코스피", "5.0"));

		assertThat(UpdateTargetJudge.candidates(rows, ETF_TICKERS)).containsExactly(kr("500000"));
	}

	private static UpdateHoldingRow row(String etf, String code, String market, String weight) {
		return new UpdateHoldingRow(etf, code, market, weight == null ? null : new BigDecimal(weight));
	}

	private static UpdateCompanyRef kr(String key) {
		return new UpdateCompanyRef(CompanyMarket.KR, key);
	}

	private static UpdateCompanyRef us(String key) {
		return new UpdateCompanyRef(CompanyMarket.US, key);
	}
}
