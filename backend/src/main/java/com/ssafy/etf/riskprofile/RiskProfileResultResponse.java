package com.ssafy.etf.riskprofile;

import static io.swagger.v3.oas.annotations.media.Schema.RequiredMode.*;

import java.util.List;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * 투자성향 테스트 채점 결과 (MVP-T04). 추천 조건(유형·투자 기간·관심 분야·위험 한도)과 축별 판정을 담는다.
 */
public record RiskProfileResultResponse(
	@Schema(nullable = true, description = RESULT_ID, example = RESULT_ID_EXAMPLE) String resultId,
	@Schema(requiredMode = REQUIRED, description = "투자 성향 유형 코드", example = "S-M-I") String profileType,
	@Schema(requiredMode = REQUIRED, description = PERIOD, example = "1년 안") String investmentPeriod,
	@Schema(requiredMode = REQUIRED, description = TOPIC, example = "반도체") String interestTopic,
	@Schema(requiredMode = REQUIRED, description = RISK_LIMIT, example = "4") int riskLimit,
	@Schema(requiredMode = REQUIRED, description = "채점한 문항 버전", example = "1") int questionVersion,
	@Schema(requiredMode = REQUIRED, description = "흔들림-담는 방식-받는 방식 순") List<RiskProfileAxisItem> axes) {

	private static final String RESULT_ID_EXAMPLE = "0b6e1f2a-1111-4222-8333-944455556666";
	private static final String PERIOD = "투자 기간: 1년 안 / 1~3년 / 3년+";
	private static final String TOPIC = "관심 분야: 반도체 / AI·기술 / 2차전지 / 상관없음";
	private static final String RESULT_ID = "비회원 임시 결과의 ID. 로그인 뒤 계정에 저장할 때 쓴다. 회원이면 null";
	private static final String RISK_LIMIT = "위험 한도(위험 수준 1~6). 1이 가장 위험하다. 비교는 isWithinRiskLimit로만 한다";

	static RiskProfileResultResponse from(RiskProfileSubmitResult result) {
		RiskProfileScore score = result.score();
		return new RiskProfileResultResponse(result.resultId(), score.profileType(), score.investmentPeriod(),
			score.interestTopic(), score.riskLimit(), result.questionVersion(),
			score.axes().stream().map(RiskProfileAxisItem::from).toList());
	}
}
