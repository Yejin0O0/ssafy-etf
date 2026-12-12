package com.ssafy.etf.recommendation;

import java.util.List;

import com.ssafy.etf.datacollect.DistributionFrequency;

/**
 * 성향 점수 계산에 쓰는 ETF 값 (MVP-L03). {@code null}은 비어 있는 값(미확인 포함)이고 그 조건은 불충족이다.
 *
 * @param etfName 상품명. TR형(앞뒤가 영문자가 아닌 'TR') 판정에 쓴다
 * @param riskLevel 위험 수준(1~6, 1이 가장 위험하다)
 * @param isMarketRepresentative 시장대표 여부
 * @param themes 테마 이름. 사전에 걸리지 않으면 빈 배열
 * @param distributionFrequency 분배 주기. {@code null}은 정보 미확인
 */
public record ProfileScoreEtf(String etfName, Integer riskLevel, Boolean isMarketRepresentative, List<String> themes,
	DistributionFrequency distributionFrequency) {
}
