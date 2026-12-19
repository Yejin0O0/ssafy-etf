package com.ssafy.etf.updates;

/**
 * 소식 상세의 다음 행동 (UPD-05 보충 '다음 행동').
 */
public enum UpdateNextActionType {
	/** [{ETF 이름} 구성 보기]. 그 ETF 상세의 구성종목 영역 */
	ETF_HOLDINGS,
	/** [ETF 상세 보기] */
	ETF_DETAIL,
	/** [ETF 상세 보기]와 정리 절차 안내(기본 개념 카드 DELISTING_MONEY) */
	DELISTING_GUIDE,
	/** 기준금리 개념 설명을 펼친다. 다른 화면으로 가지 않는다 */
	BASE_RATE_CONCEPT
}
