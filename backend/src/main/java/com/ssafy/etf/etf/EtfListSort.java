package com.ssafy.etf.etf;

/**
 * 일반 목록 정렬 (MVP-L01·L08). 정렬 키는 마지막에 항상 종목코드를 덧붙인다(ADR 0013).
 * 정렬 선택(etf-list/03)에서 값을 늘린다. 새 값은 Mapper XML의 ORDER BY에도 함께 추가한다.
 */
public enum EtfListSort {
	/** 순자산총액순(기본). 순자산총액이 비면 맨 아래 */
	NET_ASSETS_DESC("netAssets,desc");

	/** 컨트롤러 {@code sort} 파라미터가 받는 값. 새 정렬을 추가하면 함께 늘린다 */
	public static final String PARAM_PATTERN = "netAssets,desc";
	public static final String DEFAULT_PARAM = "netAssets,desc";

	private final String param;

	EtfListSort(String param) {
		this.param = param;
	}

	/** {@code sort} 파라미터(필드,방향)에 맞는 정렬. 컨트롤러가 {@link #PARAM_PATTERN}으로 먼저 거른다. */
	public static EtfListSort fromParam(String param) {
		for (EtfListSort sort : values()) {
			if (sort.param.equals(param)) {
				return sort;
			}
		}
		throw new IllegalArgumentException("지원하지 않는 정렬: " + param);
	}
}
