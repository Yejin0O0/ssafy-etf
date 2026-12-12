package com.ssafy.etf.recommendation;

/** 관심 ETF가 유사도 점수에 반영됐는지 (MVP-L05의 관심 ETF 열). */
public enum SimilarityStatus {
	/** 관심 ETF가 없다. 유사도 점수를 계산하지 않는다 */
	NO_INTEREST_ETF,
	/** 관심 ETF는 있지만 사용 가능한 임베딩이 하나도 없다. 관심 기반 계산을 빼고 반영 대기를 안내한다 */
	INTEREST_ETF_PENDING,
	/** 임베딩이 있는 관심 ETF로 유사도 점수를 계산했다 */
	REFLECTED
}
