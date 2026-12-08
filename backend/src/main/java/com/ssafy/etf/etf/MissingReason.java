package com.ssafy.etf.etf;

import java.util.Optional;

/**
 * ETF 응답의 {@code missingReasons} 맵 값 (ADR 0027, API 규약 4번).
 * BE 내부(배치·DB)에서 알 수 있는 사유 중 FE에 전달할 수 있는 세 가지다.
 * 미확인은 맵에 담지 않는다.
 */
public enum MissingReason {
	UNDISCLOSED,
	NOT_APPLICABLE,
	CHECKING;

	/** DB 원문이 세 값 중 하나가 아니면 비어 있는 값으로 보고, 호출자는 맵에 담지 않는다. */
	public static Optional<MissingReason> parse(String raw) {
		if (raw == null) {
			return Optional.empty();
		}
		for (MissingReason value : values()) {
			if (value.name().equals(raw)) {
				return Optional.of(value);
			}
		}
		return Optional.empty();
	}
}
