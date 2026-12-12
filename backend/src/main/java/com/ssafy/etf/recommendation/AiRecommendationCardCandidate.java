package com.ssafy.etf.recommendation;

import java.math.BigDecimal;
import java.time.LocalDate;

import com.ssafy.etf.datacollect.DistributionFrequency;

/**
 * AI 추천 카드 후보가 되는 상장 ETF 한 행 (MVP-L06). 비율은 DB의 퍼센트 값 그대로이고, {@code null}은 결측(미확인 포함)이다.
 * <p>
 * MyBatis가 칼럼 순서대로 생성자에 넣으므로 SQL의 SELECT 순서와 같게 둔다.
 *
 * @param themes 테마 이름 JSON 배열 원문. 걸리지 않으면 {@code []}
 * @param totalFee 총보수(퍼센트)
 * @param priceBaseDate 종가 스냅샷의 가격 기준일
 * @param etfroLastSuccessDate ETFro 마지막 성공 수집일. 한 번도 성공하지 못했으면 {@code null}
 */
record AiRecommendationCardCandidate(String ticker, String name, String assetClass, String region, String themes,
	Boolean isMarketRepresentative, Boolean isShortTermCash, BigDecimal yieldMultiple,
	DistributionFrequency distributionFrequency, Integer riskLevel, BigDecimal totalFee, Long netAssets,
	LocalDate priceBaseDate, LocalDate etfroLastSuccessDate) {

	/**
	 * 카드 데이터 기준일. 가격 기준일과 ETFro 마지막 성공 수집일 중 더 오래된 날이고, 둘 중 하나라도 없으면 {@code null}이다 (ADR 0028).
	 */
	LocalDate cardDataBaseDate() {
		if (priceBaseDate == null || etfroLastSuccessDate == null) {
			return null;
		}
		return priceBaseDate.isBefore(etfroLastSuccessDate) ? priceBaseDate : etfroLastSuccessDate;
	}
}
