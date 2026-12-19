package com.ssafy.etf.updates;

/**
 * 관련 ETF 정보의 종류 (UPD-05 보충 '관련 ETF 정보').
 */
public enum RelatedEtfInfoType {
	/** 기업 공시. 그 기업을 5% 이상 담은 상장 중인 관심 ETF가 있는 회원: '{ETF 이름} 안 비중 {N}%'와 '관심 ETF {N}개에 들어 있어요' */
	INTEREST_HOLDING,
	/** 기업 공시. 그 밖: '국내 ETF {N}개가 5% 이상 담고 있어요'. 0이면 '지금은 5% 이상 담은 국내 ETF가 없어요'(상세에만) */
	HOLDING_ETF_COUNT,
	/** ETF 자체 변화. ETF 이름과, 회원이면 관심 ETF인지 */
	ETF
}
