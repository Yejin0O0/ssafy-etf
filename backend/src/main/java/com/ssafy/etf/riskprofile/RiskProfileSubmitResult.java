package com.ssafy.etf.riskprofile;

/**
 * 제출의 채점 결과 (MVP-T04). 같은 시도의 재전송에는 첫 결과를 그대로 돌려준다.
 *
 * @param resultId 비회원 임시 결과의 ID. 회원이면 null
 * @param questionVersion 채점한 문항 버전
 */
public record RiskProfileSubmitResult(String resultId, int questionVersion, RiskProfileScore score) {
}
