package com.ssafy.etf.riskprofile;

import static io.swagger.v3.oas.annotations.media.Schema.RequiredMode.*;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * 회원 계정에 저장된 최신 테스트 결과 (MVP-T06, MVP-T12).
 */
public record RiskProfileMemberResultResponse(
	@Schema(requiredMode = REQUIRED, description = "투자 성향 유형 코드", example = "S-M-I") String profileType,
	@Schema(requiredMode = REQUIRED, description = PERIOD, example = "1년 안") String investmentPeriod,
	@Schema(requiredMode = REQUIRED, description = TOPIC, example = "반도체") String interestTopic,
	@Schema(requiredMode = REQUIRED, description = RISK_LIMIT, example = "4") int riskLimit,
	@Schema(requiredMode = REQUIRED, description = AXES) List<RiskProfileAxisItem> axes,
	@Schema(requiredMode = REQUIRED, description = "저장된 문항 버전", example = "1") int questionVersion,
	@Schema(requiredMode = REQUIRED, description = CHANGED, example = "false") boolean questionVersionChanged,
	@Schema(requiredMode = REQUIRED, description = "완료 시각", example = COMPLETED_AT_EXAMPLE) OffsetDateTime completedAt,
	@Schema(requiredMode = REQUIRED, description = VERSION, example = "1") long version) {

	private static final ZoneOffset KST = ZoneOffset.ofHours(9);
	private static final String COMPLETED_AT_EXAMPLE = "2026-12-10T09:05:00+09:00";
	private static final String PERIOD = "투자 기간: 1년 안 / 1~3년 / 3년+";
	private static final String TOPIC = "관심 분야: 반도체 / AI·기술 / 2차전지 / 상관없음";
	private static final String RISK_LIMIT = "위험 한도(위험 수준 1~6). 1이 가장 위험하다. 비교는 isWithinRiskLimit로만 한다";
	private static final String AXES = "흔들림-담는 방식-받는 방식 순. 문항 버전이 바뀌었으면 reason은 null";
	private static final String CHANGED = "저장된 문항 버전이 지금과 다르면 true. 근거 자리에 다시 하기를 안내한다(MVP-T06)";
	private static final String VERSION = "결과 버전. 결과 이전(claim) 때 사용자가 확인한 계정 결과의 버전으로 보낸다";

	static RiskProfileMemberResultResponse from(RiskProfileMemberResult result) {
		RiskProfileScore score = result.score();
		return new RiskProfileMemberResultResponse(score.profileType(), score.investmentPeriod(), score.interestTopic(),
			score.riskLimit(), score.axes().stream().map(RiskProfileAxisItem::from).toList(), result.questionVersion(),
			result.questionVersionChanged(), result.completedAt().atOffset(ZoneOffset.UTC).withOffsetSameInstant(KST),
			result.version());
	}
}
