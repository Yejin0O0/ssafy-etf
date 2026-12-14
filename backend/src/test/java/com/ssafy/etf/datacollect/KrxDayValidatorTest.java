package com.ssafy.etf.datacollect;

import static org.assertj.core.api.Assertions.*;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * KRX 일별 시세 응답의 검증 규칙 (data-pipeline.md 검증 규칙의 KRX 행, Issue #215). 종목코드·이름·수치는 가짜 값이다.
 */
class KrxDayValidatorTest {

	private static final LocalDate BASE_DATE = LocalDate.of(2026, 12, 11);
	private static final String BAS_DD = "20261211";

	@Test
	@DisplayName("검증을 통과한 행은 숫자로 바꿔 넘기고, 종목코드는 문자열 그대로 둔다")
	void acceptsValidRowsWithParsedValues() {
		Map<String, String> row = row("900001");
		row.put("CMPPREVDD_PRC", "-15");
		row.put("FLUC_RT", "-1.25");
		row.put("NAV", "10012.34");

		KrxDayValidation.Accepted accepted = accepted(KrxDayValidator.validate(BASE_DATE, List.of(row), null));

		assertThat(accepted.rows()).singleElement().satisfies(price -> {
			assertThat(price.ticker()).isEqualTo("900001");
			assertThat(price.name()).isEqualTo("가짜ETF 900001");
			assertThat(price.indexName()).isEqualTo("가짜 지수");
			assertThat(price.closePrice()).isEqualTo(10000L);
			assertThat(price.changePrice()).isEqualTo(-15L);
			assertThat(price.changeRate()).isEqualByComparingTo("-1.25");
			assertThat(price.nav()).isEqualByComparingTo("10012.34");
			assertThat(price.tradeValue()).isEqualTo(5000000L);
			assertThat(price.netAssets()).isEqualTo(900000000L);
		});
	}

	@Test
	@DisplayName("원본의 키 없음·빈 문자열은 null로 넘기고 0은 0으로 넘긴다")
	void keepsMissingAsNullAndZeroAsZero() {
		Map<String, String> row = row("900001");
		row.remove("MKTCAP");
		row.put("ACC_TRDVOL", "");
		row.put("ACC_TRDVAL", "0");
		row.put("IDX_IND_NM", "");

		KrxPriceRow price = accepted(KrxDayValidator.validate(BASE_DATE, List.of(row), null)).rows().getFirst();

		assertThat(price.marketCap()).isNull();
		assertThat(price.volume()).isNull();
		assertThat(price.tradeValue()).isZero();
		assertThat(price.indexName()).isNull();
	}

	@Test
	@DisplayName("수집 건수가 직전 거래일 비교 건수의 90% 미만이면 그 기준일 전체를 ④로 거부한다")
	void rejectsWhenCountBelowNinetyPercentOfPrevious() {
		List<Map<String, String>> rows = rows(89);

		assertThat(KrxDayValidator.validate(BASE_DATE, rows, 100)).isInstanceOf(KrxDayValidation.Rejected.class);
		assertThat(KrxDayValidator.validate(BASE_DATE, rows(90), 100)).isInstanceOf(KrxDayValidation.Accepted.class);
	}

	@Test
	@DisplayName("직전 거래일 비교 건수가 없으면 90% 검사만 검사 불가로 표시하고 나머지 검증은 적용한다")
	void skipsCountCheckWhenNoPreviousCount() {
		List<Map<String, String>> rows = rows(200);
		rows.get(0).put("TDD_CLSPRC", "0");

		KrxDayValidation.Accepted accepted = accepted(KrxDayValidator.validate(BASE_DATE, rows, null));

		assertThat(accepted.countCheckSkipped()).isTrue();
		assertThat(accepted.excludedTickers()).containsOnlyKeys("900000");
		assertThat(accepted(KrxDayValidator.validate(BASE_DATE, rows, 200)).countCheckSkipped()).isFalse();
	}

	@Test
	@DisplayName("종가가 0 이하·비어 있음, 종목명이 비어 있음, 같은 종목코드가 2행 이상이면 그 종목을 제외한다")
	void excludesInvalidClosePriceBlankNameAndDuplicateTicker() {
		List<Map<String, String>> rows = rows(1000);
		rows.get(0).put("TDD_CLSPRC", "0");
		rows.get(1).put("TDD_CLSPRC", "-10");
		rows.get(2).put("TDD_CLSPRC", "");
		rows.get(3).remove("ISU_NM");
		rows.get(4).put("ISU_CD", "900005");

		KrxDayValidation.Accepted accepted = accepted(KrxDayValidator.validate(BASE_DATE, rows, null));

		assertThat(accepted.excludedTickers()).containsOnlyKeys("900000", "900001", "900002", "900003", "900005");
		assertThat(accepted.rows()).extracting(KrxPriceRow::ticker)
			.doesNotContain("900000", "900001", "900002", "900003", "900005").hasSize(994);
		assertThat(accepted.excludedRowCount()).isEqualTo(6);
	}

	@Test
	@DisplayName("종목코드가 비었거나 6자가 아닌 행은 어느 종목인지 알 수 없어 제외하고 개수만 센다")
	void countsUnidentifiedRowsWithoutTicker() {
		List<Map<String, String>> rows = rows(300);
		rows.get(0).put("ISU_CD", "");
		rows.get(1).remove("ISU_CD");
		rows.get(2).put("ISU_CD", "9000021");

		KrxDayValidation.Accepted accepted = accepted(KrxDayValidator.validate(BASE_DATE, rows, null));

		assertThat(accepted.unidentifiedRowCount()).isEqualTo(3);
		assertThat(accepted.excludedTickers()).isEmpty();
		assertThat(accepted.excludedRowCount()).isEqualTo(3);
		assertThat(accepted.rows()).hasSize(297);
	}

	@Test
	@DisplayName("제외 행이 1%를 넘으면 그 기준일 전체를 ④로 거부하고, 1%면 저장한다")
	void rejectsDayWhenExcludedOverOnePercent() {
		List<Map<String, String>> onePercent = rows(200);
		onePercent.get(0).put("TDD_CLSPRC", "0");
		onePercent.get(1).put("ISU_CD", "");
		List<Map<String, String>> overOnePercent = rows(200);
		overOnePercent.get(0).put("TDD_CLSPRC", "0");
		overOnePercent.get(1).put("ISU_CD", "");
		overOnePercent.get(2).put("ISU_NM", "");

		assertThat(KrxDayValidator.validate(BASE_DATE, onePercent, null))
			.isInstanceOf(KrxDayValidation.Accepted.class);
		assertThat(KrxDayValidator.validate(BASE_DATE, overOnePercent, null))
			.isInstanceOf(KrxDayValidation.Rejected.class);
	}

	@Test
	@DisplayName("NAV가 0 이하이거나 비어 있으면 종목은 저장하고 NAV만 null이다")
	void keepsRowWithNullNavWhenNavNotPositive() {
		List<Map<String, String>> rows = rows(3);
		rows.get(0).put("NAV", "0");
		rows.get(1).put("NAV", "-1.5");
		rows.get(2).put("NAV", "");

		KrxDayValidation.Accepted accepted = accepted(KrxDayValidator.validate(BASE_DATE, rows, null));

		assertThat(accepted.rows()).hasSize(3).extracting(KrxPriceRow::nav).containsOnlyNulls();
		assertThat(accepted.excludedTickers()).isEmpty();
	}

	@Test
	@DisplayName("거래일인데 0건이면 ② 데이터 미반영이다")
	void notReflectedWhenEmpty() {
		assertThat(KrxDayValidator.validate(BASE_DATE, List.of(), 100))
			.isInstanceOf(KrxDayValidation.NotReflected.class);
	}

	@Test
	@DisplayName("응답 기준일(BAS_DD)이 없는 행이 있으면 ② 데이터 미반영이다")
	void notReflectedWhenBaseDateMissing() {
		List<Map<String, String>> rows = rows(3);
		rows.get(1).remove("BAS_DD");

		assertThat(KrxDayValidator.validate(BASE_DATE, rows, null))
			.isInstanceOf(KrxDayValidation.NotReflected.class);
	}

	@Test
	@DisplayName("응답 기준일이 요청한 날짜와 다르면 ② 데이터 미반영이다")
	void notReflectedWhenBaseDateDiffers() {
		List<Map<String, String>> rows = rows(3);
		rows.get(2).put("BAS_DD", "20261210");

		assertThat(KrxDayValidator.validate(BASE_DATE, rows, null))
			.isInstanceOf(KrxDayValidation.NotReflected.class);
	}

	@Test
	@DisplayName("MVP에서 쓰지 않는 숫자가 형식에 맞지 않으면 null로 두고 종목은 저장한다")
	void keepsRowWhenUnusedNumberMalformed() {
		Map<String, String> row = row("900001");
		row.put("LIST_SHRS", "-");

		KrxPriceRow price = accepted(KrxDayValidator.validate(BASE_DATE, List.of(row), null)).rows().getFirst();

		assertThat(price.listedShares()).isNull();
		assertThat(price.nav()).isEqualTo(new BigDecimal("10000.50"));
	}

	private static KrxDayValidation.Accepted accepted(KrxDayValidation validation) {
		assertThat(validation).isInstanceOf(KrxDayValidation.Accepted.class);
		return (KrxDayValidation.Accepted)validation;
	}

	private static List<Map<String, String>> rows(int count) {
		List<Map<String, String>> rows = new ArrayList<>();
		for (int i = 0; i < count; i++) {
			rows.add(row("9%05d".formatted(i)));
		}
		return rows;
	}

	/** 가짜 KRX 행. 키 이름만 실제 응답과 같다 */
	static Map<String, String> row(String ticker) {
		Map<String, String> row = new HashMap<>();
		row.put("BAS_DD", BAS_DD);
		row.put("ISU_CD", ticker);
		row.put("ISU_NM", "가짜ETF " + ticker);
		row.put("TDD_CLSPRC", "10000");
		row.put("CMPPREVDD_PRC", "10");
		row.put("FLUC_RT", "0.10");
		row.put("NAV", "10000.50");
		row.put("TDD_OPNPRC", "9990");
		row.put("TDD_HGPRC", "10010");
		row.put("TDD_LWPRC", "9980");
		row.put("ACC_TRDVOL", "500");
		row.put("ACC_TRDVAL", "5000000");
		row.put("MKTCAP", "1000000000");
		row.put("INVSTASST_NETASST_TOTAMT", "900000000");
		row.put("LIST_SHRS", "100000");
		row.put("IDX_IND_NM", "가짜 지수");
		return row;
	}
}
