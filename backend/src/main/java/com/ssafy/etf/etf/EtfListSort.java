package com.ssafy.etf.etf;

import com.ssafy.etf.global.exception.BusinessException;
import com.ssafy.etf.global.exception.CommonErrorCode;

/**
 * 일반 목록 정렬 (MVP-L01·L08). 사용자가 고른 기준 값으로만 줄 세우고 어떤 ETF도 빼거나 묶거나 내리지 않는다.
 * 기준 값이 비면 방향과 상관없이 맨 아래이고, Mapper는 {@link #getOrderBy()} 뒤에 항상 종목코드를 덧붙인다(ADR 0013).
 * 새 값은 {@link #PARAM_PATTERN}과 컨트롤러의 허용 값에도 함께 추가한다.
 */
public enum EtfListSort {
	/** 순자산총액순(기본, 투자금 많은 순) */
	NET_ASSETS_DESC(EtfListSort.NET_ASSETS, "(p.net_assets IS NULL) ASC, p.net_assets DESC"),
	/** 총보수 낮은 순(수수료 싼 순) */
	TOTAL_FEE_ASC(EtfListSort.TOTAL_FEE, "(f.total_fee IS NULL) ASC, f.total_fee ASC"),
	/** 등락률 높은 순(최근 많이 오른 순). 종가 미갱신 ETF는 등락률이 비어 맨 아래다 */
	CHANGE_RATE_DESC(EtfListSort.CHANGE_RATE, "(p.change_rate IS NULL) ASC, p.change_rate DESC"),
	/** 거래대금순(거래 많은 순). 거래대금 최소 기준으로 거르지 않는다 */
	TRADE_VALUE_DESC(EtfListSort.TRADE_VALUE, "(p.trade_value IS NULL) ASC, p.trade_value DESC");

	/** 어노테이션 상수라 enum에서 만들 수 없어 따로 두고, 테스트가 enum과 맞는지 본다 */
	public static final String NET_ASSETS = "netAssets,desc";
	public static final String TOTAL_FEE = "totalFee,asc";
	public static final String CHANGE_RATE = "changeRate,desc";
	public static final String TRADE_VALUE = "tradeValue,desc";
	/** 컨트롤러 {@code sort} 파라미터가 받는 값 */
	public static final String PARAM_PATTERN = NET_ASSETS + "|" + TOTAL_FEE + "|" + CHANGE_RATE + "|" + TRADE_VALUE;
	public static final String DEFAULT_PARAM = NET_ASSETS;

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
