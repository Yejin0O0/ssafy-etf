package com.ssafy.etf.updates;

import static org.assertj.core.api.Assertions.*;

import java.math.BigDecimal;
import java.time.LocalDate;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * ETF 변화 템플릿 문구 (updates-content.md 3절, Issue #350). 종목코드·이름·수치는 가짜 값이다.
 */
class EtfChangeTemplateTest {

	private static final LocalDate DAY = LocalDate.of(2097, 3, 6);

	@Test
	@DisplayName("총보수가 바뀌면 이전·이후 총보수 문장을 쓰고, 다른 바뀐 항목만 항목으로 쓴다")
	void totalFeeChanged() {
		TemplateUpdate update = EtfChangeTemplate.feeChange(fee(
			"{\"total_fee\": 0.500000, \"ter\": 0.600000, \"trading_cost\": 0.010000, "
				+ "\"components\": {\"운용보수\": 0.400000}}",
			"{\"total_fee\": 0.450000, \"ter\": 0.600000, \"trading_cost\": 0.020000, "
				+ "\"components\": {\"운용보수\": 0.350000}}"),
			DAY);

		assertThat(update.explanation().summary()).isEqualTo("가짜 ETF의 총보수가 연 0.5%에서 연 0.45%로 바뀌었어요.");
		assertThat(update.explanation().items()).extracting(TemplateExplanation.Item::sentence)
			.containsExactly("매매비용: 0.01% → 0.02%", "운용보수: 0.4% → 0.35%");
		assertThat(update.explanation().items()).allSatisfy(item -> assertThat(item.evidence()).isNull());
		assertThat(update.item().payload()).contains("\"before\"").contains("\"after\"");
		assertThat(update.item().title()).isEqualTo("가짜 ETF 보수 변경");
	}

	@Test
	@DisplayName("총보수는 그대로이고 다른 항목만 바뀌면 '보수 항목이 바뀌었어요' 문장을 쓴다")
	void onlyOtherItemsChanged() {
		TemplateUpdate update = EtfChangeTemplate.feeChange(fee("{\"total_fee\": 0.500000, \"ter\": 0.600000}",
			"{\"total_fee\": 0.500000, \"ter\": 0.550000}"), DAY);

		assertThat(update.explanation().summary()).isEqualTo("가짜 ETF의 보수 항목이 바뀌었어요. 총보수는 연 0.5%로 그대로예요.");
		assertThat(update.explanation().items()).extracting(TemplateExplanation.Item::sentence)
			.containsExactly("합성총보수: 0.6% → 0.55%");
	}

	@Test
	@DisplayName("총보수 값이 한쪽에 없으면 숫자 문장 대신 '보수 정보가 바뀌었어요'를 쓰고 있는 쪽만 항목으로 남긴다")
	void totalFeeMissingOnOneSide() {
		TemplateUpdate update = EtfChangeTemplate.feeChange(fee("{\"total_fee\": null, \"ter\": 0.600000}",
			"{\"total_fee\": 0.300000, \"ter\": 0.600000}"), DAY);

		assertThat(update.explanation().summary()).isEqualTo("가짜 ETF의 보수 정보가 바뀌었어요.");
		assertThat(update.explanation().items()).extracting(TemplateExplanation.Item::sentence)
			.containsExactly("총보수: 연 0.3%(이후)");
	}

	@Test
	@DisplayName("상장일이 없으면 날짜 문장을 빼고, 지급일이 없는 분배금은 지급기준일 항목만 둔다")
	void dropsMissingValues() {
		TemplateUpdate listing = EtfChangeTemplate.listing(new EtfChangeRows.Listing("908301", "가짜 ETF", null), DAY);
		TemplateUpdate distribution = EtfChangeTemplate.distribution(new EtfChangeRows.Distribution("908301",
			"가짜 ETF", LocalDate.of(2097, 2, 27), null, new BigDecimal("50.50")), DAY);

		assertThat(listing.explanation().summary()).isEqualTo("가짜 ETF가 새로 상장했어요.");
		assertThat(distribution.item().title()).isEqualTo("가짜 ETF 분배금 50.5원");
		assertThat(distribution.item().sourceKey()).isEqualTo("DISTRIBUTION:908301:2097-02-27");
		assertThat(distribution.explanation().items()).extracting(TemplateExplanation.Item::sentence)
			.containsExactly("지급기준일: 2097년 2월 27일");
	}

	private static EtfChangeRows.FeeChange fee(String before, String after) {
		return new EtfChangeRows.FeeChange("908301", "가짜 ETF", before, after);
	}
}
