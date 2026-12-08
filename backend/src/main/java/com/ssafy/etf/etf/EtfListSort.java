package com.ssafy.etf.etf;

import com.ssafy.etf.global.exception.BusinessException;
import com.ssafy.etf.global.exception.CommonErrorCode;

/**
 * 일반 목록 정렬 (MVP-L01·L08). Mapper는 {@link #getOrderBy()} 뒤에 항상 종목코드를 덧붙인다(ADR 0013).
 * 정렬 선택(etf-list/03)에서 값을 늘린다. 새 값은 {@link #PARAM_PATTERN}에도 함께 추가한다.
 */
public enum EtfListSort {
	/** 순자산총액순(기본). 순자산총액이 비면 맨 아래 */
	NET_ASSETS_DESC("netAssets,desc", "(p.net_assets IS NULL) ASC, p.net_assets DESC");

	/** 컨트롤러 {@code sort} 파라미터가 받는 값. 어노테이션 상수라 enum에서 만들 수 없어 따로 두고, 테스트가 맞는지 본다 */
	public static final String PARAM_PATTERN = "netAssets,desc";
	public static final String DEFAULT_PARAM = "netAssets,desc";

	private final String param;
	private final String orderBy;

	EtfListSort(String param, String orderBy) {
		this.param = param;
		this.orderBy = orderBy;
	}

	public String getParam() {
		return param;
	}

	/** Mapper XML이 {@code ${}}로 넣는 ORDER BY 앞부분. 사용자 입력이 아닌 상수다 */
	public String getOrderBy() {
		return orderBy;
	}

	/** {@code sort} 파라미터(필드,방향)에 맞는 정렬. 없으면 400 INVALID_INPUT이다. */
	public static EtfListSort fromParam(String param) {
		for (EtfListSort sort : values()) {
			if (sort.param.equals(param)) {
				return sort;
			}
		}
		throw new BusinessException(CommonErrorCode.INVALID_INPUT, "지원하지 않는 정렬입니다: " + param);
	}
}
