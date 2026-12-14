package com.ssafy.etf.etf;

/**
 * ETF 응답 {@code missingReasons} 맵의 키 상수 (ADR 0027).
 * 목록·상세·추천 카드가 같은 필드를 가리킬 때 같은 키를 쓴다.
 * 필드 이름·위치를 바꾸면 이 값도 같은 PR에서 바꾼다.
 */
public final class EtfMissingKeys {

	public static final String RISK_LEVEL = "riskLevel";
	/** 상세 환헤지 여부. 국내 ETF는 해당 없음이다 (MVP-D02) */
	public static final String CURRENCY_HEDGED = "currencyHedged";
	/** 상세 기간 수익률. 상장 기간이 그 기간보다 짧으면 해당 없음이다 (MVP-D02) */
	public static final String RETURNS_ONE_MONTH = "returns.oneMonth";
	public static final String RETURNS_THREE_MONTH = "returns.threeMonth";
	public static final String RETURNS_ONE_YEAR = "returns.oneYear";
	public static final String RETURNS_TWO_YEAR = "returns.twoYear";

	private EtfMissingKeys() {
		// 인스턴스를 만들지 않는다
	}
}
