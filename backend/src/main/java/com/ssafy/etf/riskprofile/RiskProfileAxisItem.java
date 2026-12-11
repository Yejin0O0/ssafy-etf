package com.ssafy.etf.riskprofile;

import static io.swagger.v3.oas.annotations.media.Schema.RequiredMode.*;

import io.swagger.v3.oas.annotations.media.Schema;

/** 성향 축 하나의 판정 (MVP-T04·T05). */
public record RiskProfileAxisItem(
	@Schema(requiredMode = REQUIRED, description = AXIS, allowableValues = {
		"SWING", "BASKET", "PAYOUT"}) String axis,
	@Schema(requiredMode = REQUIRED, description = "판정값", allowableValues = {"S", "D", "M", "T", "I", "G"}) String side,
	@Schema(nullable = true, description = REASON) String reason) {

	private static final String REASON = "축별 근거 문장. 콘텐츠가 정해지기 전이거나 회원 결과의 문항 버전이 바뀌었으면 null";
	private static final String AXIS = "SWING 가격이 출렁일 때, BASKET 담는 방식, PAYOUT 받는 방식";

	static RiskProfileAxisItem from(RiskProfileScore.Axis axis) {
		return new RiskProfileAxisItem(axis.axis(), axis.side(), axis.reason());
	}
}
