package com.ssafy.etf.riskprofile;

import java.time.LocalDateTime;

/**
 * 회원 계정에 저장된 최신 테스트 결과 (MVP-T06, MVP-T12). 위험 한도와 근거 문장은 저장한 유형·투자 기간으로 다시 만든 값이다.
 *
 * @param score 유형·추천 조건·위험 한도·축별 판정. 문항 버전이 바뀌었으면 근거 문장은 null
 * @param questionVersion 저장된 문항 버전
 * @param questionVersionChanged 저장된 문항 버전이 지금 문항 버전과 다르면 true
 * @param completedAt 완료 시각 (UTC)
 * @param version 결과 버전. 다시 테스트하거나 결과를 이전하면 오른다. 결과 이전(claim) 때 사용자가 확인한 버전으로 보낸다
 */
public record RiskProfileMemberResult(RiskProfileScore score, int questionVersion, boolean questionVersionChanged,
	LocalDateTime completedAt, long version) {
}
