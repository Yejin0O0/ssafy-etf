package com.ssafy.etf.etf;

import static org.assertj.core.api.Assertions.*;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.Instant;

import javax.sql.DataSource;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;

import com.ssafy.etf.global.exception.BusinessException;
import com.ssafy.etf.support.DbTest;

/**
 * 비교 후보 ETF의 실제 DB 판정 (CMP-03, Issue #326). 같은 지수 ETF와 주요 종목 겹침 ETF의 판정·제외·정렬을 공개 테이블로 확인한다.
 */
@DbTest
@Import(EtfCompareCandidatesService.class)
class EtfCompareCandidatesFlowTest {

	private static final Timestamp NOW = Timestamp.from(Instant.parse("2026-12-11T00:00:00Z"));
	private static final String KRX_INDEX = "비교테스트 200";

	@Autowired
	private EtfCompareCandidatesService service;
	@Autowired
	private DataSource dataSource;

	private JdbcTemplate jdbc;

	@BeforeEach
	void setUp() {
		jdbc = new JdbcTemplate(dataSource);
	}

	@Test
	@DisplayName("같은 지수 ETF는 KRX 지수명이 같은 ETF가 순자산총액 큰 순으로 최대 3개 오고, 순자산총액이 없으면 뒤, 같으면 종목코드 순이다")
	void sameIndexSortedByNetAssets() {
		etf("C30000", KRX_INDEX, null, 1000L, "0.15");
		etf("C30001", KRX_INDEX, null, 500L, "0.05");
		etf("C30002", KRX_INDEX, null, null, null);
		etf("C30003", KRX_INDEX, null, 3000L, "0.09");
		etf("C30004", KRX_INDEX, null, 500L, "0.07");

		EtfCompareCandidatesResponse result = service.get("C30000");

		assertThat(result.sameIndex()).extracting(SameIndexCandidate::ticker)
			.containsExactly("C30003", "C30001", "C30004");
		SameIndexCandidate first = result.sameIndex().get(0);
		assertThat(first.name()).isEqualTo("테스트C30003");
		assertThat(first.indexName()).isEqualTo(KRX_INDEX);
		assertThat(first.totalFee()).isEqualByComparingTo("0.0009");
		assertThat(first.netAssets()).isEqualTo(3000L);
		assertThat(first.yieldMultiple()).isEqualByComparingTo("1");
	}

	@Test
	@DisplayName("같은 지수 ETF에서 순자산총액이 없는 ETF는 값이 있는 ETF 뒤에 온다")
	void sameIndexNullNetAssetsLast() {
		etf("C30100", KRX_INDEX, null, 1000L, null);
		etf("C30101", KRX_INDEX, null, null, null);
		etf("C30102", KRX_INDEX, null, 1L, null);

		assertThat(service.get("C30100").sameIndex()).extracting(SameIndexCandidate::ticker)
			.containsExactly("C30102", "C30101");
	}

	@Test
	@DisplayName("지수명은 공백만 정리해 글자가 모두 같아야 같은 지수다. PR·TR이 다르거나 대소문자가 다르면 오지 않는다")
	void sameIndexNeedsExactNameAfterSpaceCleanup() {
		etf("C30200", "비교테스트 200 TR", null, 1000L, null);
		etf("C30201", "  비교테스트   200 TR ", null, 900L, null);
		etf("C30202", "비교테스트 200 PR", null, 800L, null);
		etf("C30203", "비교테스트 200", null, 700L, null);
		etf("C30210", "Compare Index", null, 1000L, null);
		etf("C30211", "COMPARE INDEX", null, 900L, null);

		assertThat(service.get("C30200").sameIndex()).extracting(SameIndexCandidate::ticker)
			.containsExactly("C30201");
		assertThat(service.get("C30210").sameIndex()).isEmpty();
	}

	@Test
	@DisplayName("KRX 지수명이 없는 기준 ETF는 ETFro 지수명끼리만 비교하고, KRX 이름과 ETFro 이름을 섞어 맞추지 않는다")
	void etfroIndexOnlyWhenKrxMissing() {
		etf("C30300", null, "비교ETFro지수", 1000L, null);
		etf("C30301", null, "비교ETFro지수", 900L, null);
		// 이 ETF의 ETFro 이름은 같지만 KRX 이름이 있어 KRX 이름끼리 비교되는 ETF다. 기준은 ETFro 이름끼리 비교하므로 ETFro 이름이 같으면 온다
		etf("C30302", "다른KRX지수", "비교ETFro지수", 800L, null);
		// KRX 이름이 기준의 ETFro 이름과 같아도 출처가 달라 오지 않는다
		etf("C30303", "비교ETFro지수", null, 700L, null);
		// 기준은 KRX 이름이 있으니 ETFro 이름이 같아도 오지 않는다
		etf("C30304", "비교KRX지수", "비교ETFro지수", 600L, null);

		assertThat(service.get("C30300").sameIndex()).extracting(SameIndexCandidate::ticker)
			.containsExactly("C30301", "C30302", "C30304");
		assertThat(service.get("C30304").sameIndex()).isEmpty();
	}

	@Test
	@DisplayName("같은 지수 ETF의 indexName은 비교에 쓴 출처의 지수명이다")
	void sameIndexNameFromComparedSource() {
		etf("C30400", null, "비교ETFro지수2", 1000L, null);
		etf("C30401", "어떤KRX지수", "비교ETFro지수2", 900L, null);

		assertThat(service.get("C30400").sameIndex()).extracting(SameIndexCandidate::indexName)
			.containsExactly("비교ETFro지수2");
	}

	@Test
	@DisplayName("상위 10개 중 3개 이상 같은 ETF가 겹친 개수 많은 순, 같으면 순자산총액 큰 순으로 최대 3개 오고, 겹친 개수와 기준 순위 순 앞 2개 종목명이 온다")
	void holdingOverlapSortedByCount() {
		etf("C31000", null, null, 1000L, null);
		holdings("C31000", "ZA01", "ZA02", "ZA03", "ZA04", "ZA05", "ZA06");
		etf("C31001", null, null, 100L, "0.25");
		holdings("C31001", "ZA06", "ZA05", "ZA04");
		etf("C31002", null, null, 200L, null);
		holdings("C31002", "ZA01", "ZA02", "ZA03", "ZA04", "ZA05");
		etf("C31003", null, null, 900L, null);
		holdings("C31003", "ZA03", "ZA01", "ZA02");
		etf("C31004", null, null, 50L, null);
		holdings("C31004", "ZA01", "ZA02", "ZA03");
		etf("C31005", null, null, 9999L, null);
		holdings("C31005", "ZA01", "ZA02");

		EtfCompareCandidatesResponse result = service.get("C31000");

		assertThat(result.holdingOverlap()).extracting(HoldingOverlapCandidate::ticker)
			.containsExactly("C31002", "C31003", "C31001");
		assertThat(result.holdingOverlap()).extracting(HoldingOverlapCandidate::overlapCount)
			.containsExactly(5, 3, 3);
		assertThat(result.holdingOverlap().get(1).overlapNames()).containsExactly("종목ZA01", "종목ZA02");
		HoldingOverlapCandidate last = result.holdingOverlap().get(2);
		assertThat(last.overlapNames()).containsExactly("종목ZA04", "종목ZA05");
		assertThat(last.name()).isEqualTo("테스트C31001");
		assertThat(last.totalFee()).isEqualByComparingTo("0.0025");
		assertThat(last.netAssets()).isEqualTo(100L);
	}

	@Test
	@DisplayName("주요 종목은 현금·파생 행을 뺀 순위 순 상위 10개다. 11번째 종목과 현금·파생 행은 겹침에 들지 않는다")
	void holdingOverlapUsesTopTenWithoutCashOrDerivative() {
		etf("C31100", null, null, 1000L, null);
		jdbc.update("INSERT INTO etf_holding (ticker, holding_rank, name, code, is_cash_or_derivative) "
			+ "VALUES ('C31100', 1, '현금', 'ZB00', true)");
		for (int rank = 2; rank <= 12; rank++) {
			holding("C31100", rank, "ZB" + String.format("%02d", rank - 1));
		}
		// 기준의 현금 행 code와 기준의 11번째 종목(ZB11)만 같으면 2개라 후보가 아니다
		etf("C31101", null, null, 100L, null);
		holdings("C31101", "ZB00", "ZB10", "ZB11");
		// 현금·파생을 뺀 뒤 상위 10개(ZB01~ZB10) 중 3개가 같다
		etf("C31102", null, null, 100L, null);
		holdings("C31102", "ZB08", "ZB09", "ZB10");
		// 대상 ETF의 현금·파생 행은 code가 같아도 세지 않는다(2개만 같다)
		etf("C31103", null, null, 100L, null);
		jdbc.update("INSERT INTO etf_holding (ticker, holding_rank, name, code, is_cash_or_derivative) "
			+ "VALUES ('C31103', 1, '선물', 'ZB01', true)");
		holding("C31103", 2, "ZB02");
		holding("C31103", 3, "ZB03");
		// 대상 ETF도 현금·파생 행을 뺀 뒤 상위 10개를 센다. 현금 행이 빠져 원래 11번째인 ZB06이 10번째가 되어 3개가 같다
		etf("C31104", null, null, 100L, null);
		jdbc.update("INSERT INTO etf_holding (ticker, holding_rank, name, code, is_cash_or_derivative) "
			+ "VALUES ('C31104', 1, '원화현금', 'ZY00', true)");
		for (int rank = 2; rank <= 8; rank++) {
			holding("C31104", rank, "ZY" + String.format("%02d", rank));
		}
		holding("C31104", 9, "ZB04");
		holding("C31104", 10, "ZB05");
		holding("C31104", 11, "ZB06");
		holding("C31104", 12, "ZB07");

		assertThat(service.get("C31100").holdingOverlap()).extracting(HoldingOverlapCandidate::ticker)
			.containsExactly("C31102", "C31104");
		assertThat(service.get("C31100").holdingOverlap()).extracting(HoldingOverlapCandidate::overlapCount)
			.containsExactly(3, 3);
	}

	@Test
	@DisplayName("같은 종목은 code가 같을 때다. 이름이 같아도 code가 다르면 같은 종목이 아니다")
	void sameHoldingByCodeNotName() {
		etf("C31200", null, null, 1000L, null);
		holdings("C31200", "ZC01", "ZC02", "ZC03");
		etf("C31201", null, null, 100L, null);
		jdbc.update("INSERT INTO etf_holding (ticker, holding_rank, name, code, is_cash_or_derivative) VALUES "
			+ "('C31201', 1, '종목ZC01', 'ZC01', false), ('C31201', 2, '종목ZC02', 'ZC02', false), "
			+ "('C31201', 3, '종목ZC03', 'ZC99', false)");

		assertThat(service.get("C31200").holdingOverlap()).isEmpty();
	}

	@Test
	@DisplayName("겹친 종목명은 한글명이 있으면 한글명이다")
	void overlapNamesPreferKoreanName() {
		etf("C31300", null, null, 1000L, null);
		jdbc.update("INSERT INTO etf_holding (ticker, holding_rank, name, name_ko, code, is_cash_or_derivative) "
			+ "VALUES ('C31300', 1, 'APPLE INC', '애플', 'ZD01', false), "
			+ "('C31300', 2, 'MICROSOFT CORP', '마이크로소프트', 'ZD02', false), "
			+ "('C31300', 3, 'NVIDIA CORP', NULL, 'ZD03', false)");
		etf("C31301", null, null, 100L, null);
		holdings("C31301", "ZD01", "ZD02", "ZD03");

		assertThat(service.get("C31300").holdingOverlap().get(0).overlapNames())
			.containsExactly("애플", "마이크로소프트");
	}

	@Test
	@DisplayName("겹친 종목명은 이름이 없는 종목을 건너뛰고 다음 순위 종목명을 쓴다. 겹친 개수에는 그대로 센다")
	void overlapNamesSkipNamelessHolding() {
		etf("C31310", null, null, 1000L, null);
		jdbc.update("INSERT INTO etf_holding (ticker, holding_rank, name, name_ko, code, is_cash_or_derivative) "
			+ "VALUES ('C31310', 1, NULL, NULL, 'ZD11', false), "
			+ "('C31310', 2, '종목ZD12', NULL, 'ZD12', false), "
			+ "('C31310', 3, '종목ZD13', NULL, 'ZD13', false)");
		etf("C31311", null, null, 100L, null);
		holdings("C31311", "ZD11", "ZD12", "ZD13");

		HoldingOverlapCandidate candidate = service.get("C31310").holdingOverlap().get(0);

		assertThat(candidate.overlapCount()).isEqualTo(3);
		assertThat(candidate.overlapNames()).containsExactly("종목ZD12", "종목ZD13");
	}

	@Test
	@DisplayName("같은 지수 ETF에 든 ETF는 주요 종목 겹침 ETF에 다시 나오지 않는다")
	void sameIndexExcludedFromHoldingOverlap() {
		etf("C31400", KRX_INDEX, null, 1000L, null);
		holdings("C31400", "ZE01", "ZE02", "ZE03");
		etf("C31401", KRX_INDEX, null, 100L, null);
		holdings("C31401", "ZE01", "ZE02", "ZE03");
		etf("C31402", null, null, 100L, null);
		holdings("C31402", "ZE01", "ZE02", "ZE03");

		EtfCompareCandidatesResponse result = service.get("C31400");

		assertThat(result.sameIndex()).extracting(SameIndexCandidate::ticker).containsExactly("C31401");
		assertThat(result.holdingOverlap()).extracting(HoldingOverlapCandidate::ticker).containsExactly("C31402");
	}

	@Test
	@DisplayName("같은 지수 ETF가 3개를 넘어 목록에서 잘린 ETF도 주요 종목 겹침 ETF에 나오지 않는다")
	void sameIndexBeyondLimitExcludedFromHoldingOverlap() {
		etf("C31410", KRX_INDEX, null, 1000L, null);
		holdings("C31410", "ZE11", "ZE12", "ZE13");
		for (String ticker : new String[] {"C31411", "C31412", "C31413", "C31414"}) {
			etf(ticker, KRX_INDEX, null, 100L, null);
			holdings(ticker, "ZE11", "ZE12", "ZE13");
		}

		EtfCompareCandidatesResponse result = service.get("C31410");

		assertThat(result.sameIndex()).extracting(SameIndexCandidate::ticker)
			.containsExactly("C31411", "C31412", "C31413");
		assertThat(result.holdingOverlap()).isEmpty();
	}

	@Test
	@DisplayName("자기 자신, 상장폐지 ETF, 추종 배수가 다르거나 미확인인 ETF는 두 목록 어디에도 없다")
	void excludesSelfDelistedAndOtherYieldMultiple() {
		etf("C31500", KRX_INDEX, null, 1000L, null);
		holdings("C31500", "ZF01", "ZF02", "ZF03");
		etf("C31501", KRX_INDEX, null, 100L, null);
		jdbc.update("UPDATE etf SET listing_status = 'DELISTED' WHERE ticker = 'C31501'");
		etf("C31502", KRX_INDEX, null, 100L, null);
		jdbc.update("UPDATE etf SET yield_multiple = 2 WHERE ticker = 'C31502'");
		etf("C31503", KRX_INDEX, null, 100L, null);
		jdbc.update("UPDATE etf SET yield_multiple = NULL WHERE ticker = 'C31503'");
		for (String ticker : new String[] {"C31511", "C31512", "C31513"}) {
			etf(ticker, null, null, 100L, null);
			holdings(ticker, "ZF01", "ZF02", "ZF03");
		}
		jdbc.update("UPDATE etf SET listing_status = 'DELISTED' WHERE ticker = 'C31511'");
		jdbc.update("UPDATE etf SET yield_multiple = -1 WHERE ticker = 'C31512'");
		jdbc.update("UPDATE etf SET yield_multiple = NULL WHERE ticker = 'C31513'");

		EtfCompareCandidatesResponse result = service.get("C31500");

		assertThat(result.sameIndex()).isEmpty();
		assertThat(result.holdingOverlap()).isEmpty();
	}

	@Test
	@DisplayName("추종 배수가 1.00과 1처럼 표기만 다르면 같은 배수다")
	void sameYieldMultipleByValue() {
		etf("C31600", KRX_INDEX, null, 1000L, null);
		jdbc.update("UPDATE etf SET yield_multiple = 2 WHERE ticker IN ('C31600')");
		etf("C31601", KRX_INDEX, null, 100L, null);
		jdbc.update("UPDATE etf SET yield_multiple = 2.00 WHERE ticker IN ('C31601')");

		assertThat(service.get("C31600").sameIndex()).extracting(SameIndexCandidate::yieldMultiple)
			.allSatisfy(multiple -> assertThat(multiple).isEqualByComparingTo("2"));
		assertThat(service.get("C31600").sameIndex()).hasSize(1);
	}

	@Test
	@DisplayName("기준 ETF의 추종 배수가 미확인이면 두 목록 모두 빈 배열이다")
	void baseWithUnknownYieldMultipleHasNoCandidates() {
		etf("C31700", KRX_INDEX, null, 1000L, null);
		holdings("C31700", "ZG01", "ZG02", "ZG03");
		jdbc.update("UPDATE etf SET yield_multiple = NULL WHERE ticker = 'C31700'");
		etf("C31701", KRX_INDEX, null, 100L, null);
		holdings("C31701", "ZG01", "ZG02", "ZG03");

		EtfCompareCandidatesResponse result = service.get("C31700");

		assertThat(result.sameIndex()).isEmpty();
		assertThat(result.holdingOverlap()).isEmpty();
	}

	@Test
	@DisplayName("기준 ETF의 주요 종목이 현금·파생을 뺀 뒤 3개 미만이면 holdingOverlap은 빈 배열이다")
	void baseWithFewerThanThreeHoldingsHasNoOverlap() {
		etf("C31800", null, null, 1000L, null);
		holdings("C31800", "ZH01", "ZH02");
		jdbc.update("INSERT INTO etf_holding (ticker, holding_rank, name, code, is_cash_or_derivative) "
			+ "VALUES ('C31800', 3, '원화현금', 'ZH03', true)");
		etf("C31801", null, null, 100L, null);
		holdings("C31801", "ZH01", "ZH02", "ZH03");

		assertThat(service.get("C31800").holdingOverlap()).isEmpty();
	}

	@Test
	@DisplayName("상장폐지 ETF가 기준이면 두 목록 모두 빈 배열이다")
	void delistedBaseHasNoCandidates() {
		etf("C31900", KRX_INDEX, null, 1000L, null);
		holdings("C31900", "ZI01", "ZI02", "ZI03");
		jdbc.update("UPDATE etf SET listing_status = 'DELISTED' WHERE ticker = 'C31900'");
		etf("C31901", KRX_INDEX, null, 100L, null);
		holdings("C31901", "ZI01", "ZI02", "ZI03");

		EtfCompareCandidatesResponse result = service.get("C31900");

		assertThat(result.sameIndex()).isEmpty();
		assertThat(result.holdingOverlap()).isEmpty();
	}

	@Test
	@DisplayName("없는 종목코드면 상세 API와 같은 ETF_NOT_FOUND다")
	void unknownTickerIsNotFound() {
		assertThatThrownBy(() -> service.get("C39999"))
			.isInstanceOfSatisfying(BusinessException.class,
				exception -> assertThat(exception.getErrorCode()).isEqualTo(EtfErrorCode.ETF_NOT_FOUND));
	}

	/** 추종 배수 1인 상장 ETF. 지수명·순자산총액·총보수(퍼센트)는 없으면 null */
	private void etf(String ticker, String indexNameKrx, String indexNameEtfro, Long netAssets, String totalFee) {
		jdbc.update("INSERT INTO etf (ticker, name, listing_status, index_name_krx, index_name_etfro, yield_multiple, "
			+ "created_at, updated_at) VALUES (?, ?, 'LISTED', ?, ?, 1, ?, ?)", ticker, "테스트" + ticker,
			indexNameKrx, indexNameEtfro, NOW, NOW);
		if (netAssets != null) {
			jdbc.update(
				"INSERT INTO etf_current_price (ticker, price_base_date, close_price, change_rate, trade_value, "
					+ "net_assets, is_stale) VALUES (?, '2026-12-10', 10000, 0, 0, ?, false)",
				ticker, netAssets);
		}
		if (totalFee != null) {
			jdbc.update("INSERT INTO etf_fee (ticker, total_fee, as_of) VALUES (?, ?, '2026-11-30')", ticker,
				new BigDecimal(totalFee));
		}
	}

	/** 순위 1부터 차례로 종목 행을 넣는다. 이름은 '종목' + code다 */
	private void holdings(String ticker, String... codes) {
		for (int index = 0; index < codes.length; index++) {
			holding(ticker, index + 1, codes[index]);
		}
	}

	private void holding(String ticker, int rank, String code) {
		jdbc.update("INSERT INTO etf_holding (ticker, holding_rank, name, code, is_cash_or_derivative) "
			+ "VALUES (?, ?, ?, ?, false)", ticker, rank, "종목" + code, code);
	}
}
