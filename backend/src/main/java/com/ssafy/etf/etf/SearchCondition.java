package com.ssafy.etf.etf;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * 해석 조건 하나 (GLOSSARY 해석 조건, MVP-L10 보충).
 *
 * @param key 조건 종류
 * @param value 필터 조건의 값(분류 코드·테마 이름·위험 한도 단계·LEVERAGE/INVERSE·true/false·운용사 이름). 정렬 조건은 {@code null}
 */
// @formatter:off (필드 명세가 한 줄 120자를 넘는다)
public record SearchCondition(
	@Schema(requiredMode = Schema.RequiredMode.REQUIRED, type = "string", allowableValues = {"assetClass", "region",
		"theme", "riskLevel", "yieldMultiple", "currencyHedged", "issuer", "totalFee",
		"distributionRate"}) SearchConditionKey key,
	@Schema(requiredMode = Schema.RequiredMode.REQUIRED, nullable = true, description = "필터 조건의 값. 정렬 조건은 null")
	String value) {
// @formatter:on

	/** 해석 결과를 가리키는 키를 만들 때 쓰는 한 줄 표기 */
	String canonical() {
		return key.getParam() + "=" + (value == null ? "" : value);
	}

}
