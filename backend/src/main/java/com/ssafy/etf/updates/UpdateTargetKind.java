package com.ssafy.etf.updates;

/**
 * 소식이 가리키는 대상({@code update_item.target_kind}). 기업 공시는 COMPANY, ETF 자체 변화는 ETF, 기준금리는 MARKET이다.
 */
public enum UpdateTargetKind {
	COMPANY,
	ETF,
	MARKET
}
