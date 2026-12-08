package com.ssafy.etf.etf;

/**
 * ETF 응답 {@code missingReasons} 맵의 키 상수 (ADR 0027).
 * 목록·상세·추천 카드가 같은 필드를 가리킬 때 같은 키를 쓴다.
 * 필드 이름·위치를 바꾸면 이 값도 같은 PR에서 바꾼다.
 */
public final class EtfMissingKeys {

	public static final String RISK_LEVEL = "riskLevel";

	private EtfMissingKeys() {
		// 인스턴스를 만들지 않는다
	}
}
