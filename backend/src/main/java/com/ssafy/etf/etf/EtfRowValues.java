package com.ssafy.etf.etf;

import java.math.BigDecimal;
import java.util.Map;

/**
 * 일반 목록·관심 ETF 목록 행이 함께 쓰는 값 변환. 두 목록의 행 값이 같게 나가도록 한곳에 둔다.
 */
public final class EtfRowValues {

	private static final BigDecimal PERCENT = BigDecimal.valueOf(100);

	private EtfRowValues() {
		// 인스턴스를 만들지 않는다
	}

	/** DB의 퍼센트 값을 응답의 비율(소수)로 바꾼다. 결측은 그대로 {@code null}이다. */
	public static BigDecimal ratio(BigDecimal percent) {
		return percent == null ? null : percent.divide(PERCENT);
	}

	/**
	 * 행의 {@code missingReasons}. 위험 수준은 CHECKING일 때만 사유를 담고, 그 밖의 결측은 미확인으로 보고 담지 않는다
	 * (risk-level.md 1-4).
	 */
	public static Map<String, MissingReason> missingReasons(Integer riskLevel, String riskMissingReason) {
		if (riskLevel != null) {
			return Map.of();
		}
		return MissingReason.parse(riskMissingReason)
			.filter(reason -> reason == MissingReason.CHECKING)
			.map(reason -> Map.of(EtfMissingKeys.RISK_LEVEL, reason))
			.orElseGet(Map::of);
	}
}
