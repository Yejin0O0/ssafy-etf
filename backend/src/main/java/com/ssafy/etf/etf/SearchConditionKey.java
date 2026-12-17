package com.ssafy.etf.etf;

import java.util.EnumSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import com.fasterxml.jackson.annotation.JsonValue;

/**
 * 해석 조건의 종류 (MVP-L10 보충 해석 조건 표). 선언 순서가 표 순서이고, 정렬 조건이 여럿이면 이 순서로 줄 세운다.
 * {@link #getParam()}은 응답의 {@code key}이자 조건 빼기({@code drop}) 값이다.
 */
public enum SearchConditionKey {
	/** 자산 유형 코드(ERD 표) */
	ASSET_CLASS("assetClass", false),
	/** 투자 지역 코드 */
	REGION("region", false),
	/** 테마 이름(분류 규칙 테마 키워드 사전) */
	THEME("theme", false),
	/** 위험 수준 조건. 값은 위험 한도와 같은 단계(1~6)이고 비교는 isWithinRiskLimit로만 한다(ADR 0021) */
	RISK_LEVEL("riskLevel", false),
	/** 추종 배수. LEVERAGE(1보다 큼) 또는 INVERSE(음수) */
	YIELD_MULTIPLE("yieldMultiple", false),
	/** 환헤지. true는 환헤지, false는 환노출 */
	CURRENCY_HEDGED("currencyHedged", false),
	/** 운용사 이름. 상장 ETF의 운용사 값 중 하나다 */
	ISSUER("issuer", false),
	/** 정렬: 총보수 낮은 순. 값이 없다 */
	TOTAL_FEE("totalFee", true),
	/** 정렬: 최근 12개월 분배율 높은 순. 값이 없다 */
	DISTRIBUTION_RATE("distributionRate", true);

	/** {@code drop} 파라미터가 받는 값 */
	public static final String PARAM_PATTERN = "assetClass|region|theme|riskLevel|yieldMultiple|currencyHedged|issuer"
		+ "|totalFee|distributionRate";

	private final String param;
	private final boolean sort;

	SearchConditionKey(String param, boolean sort) {
		this.param = param;
		this.sort = sort;
	}

	/** 응답에도 이 이름으로 나간다 */
	@JsonValue
	public String getParam() {
		return param;
	}

	/** 정렬 조건이면 참, 필터 조건이면 거짓 */
	public boolean isSort() {
		return sort;
	}

	public static Optional<SearchConditionKey> fromParam(String param) {
		for (SearchConditionKey key : values()) {
			if (key.param.equals(param)) {
				return Optional.of(key);
			}
		}
		return Optional.empty();
	}

	/** {@code drop} 파라미터 값을 조건 종류로 바꾼다. 값은 컨트롤러가 {@link #PARAM_PATTERN}으로 검사한다. {@code null}이면 빈 집합이다 */
	public static Set<SearchConditionKey> fromParams(List<String> params) {
		Set<SearchConditionKey> keys = EnumSet.noneOf(SearchConditionKey.class);
		if (params != null) {
			params.forEach(param -> fromParam(param).ifPresent(keys::add));
		}
		return keys;
	}
}
