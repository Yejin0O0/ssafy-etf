package com.ssafy.etf.datacollect;

import java.util.List;

/**
 * 분류 계산 결과. {@code null}은 판정할 원본이 없어 정하지 못한 값(미확인)이다.
 *
 * @param assetClass 자산 유형
 * @param region 투자 지역
 * @param themes 테마 이름. 사전에 걸리지 않으면 빈 배열
 * @param isMarketRepresentative 시장대표 여부
 * @param isShortTermCash 단기 자금용
 * @param currencyHedged 환헤지 여부. 국내는 {@code null}(해당 없음)
 */
public record EtfClassification(AssetClass assetClass, Region region, List<String> themes,
	Boolean isMarketRepresentative, Boolean isShortTermCash, Boolean currencyHedged) {
}
