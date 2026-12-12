package com.ssafy.etf.recommendation;

/**
 * 추천 점수를 매길 후보 ETF (MVP-L05).
 *
 * @param ticker 종목코드. 마지막 동점 처리 키다
 * @param netAssets 종가 스냅샷의 순자산총액(원). {@code null}은 결측이고 동점일 때 실제 값 뒤에 놓인다
 * @param etf 성향 점수 계산에 쓰는 값
 */
public record RecommendationCandidate(String ticker, Long netAssets, ProfileScoreEtf etf) {
}
