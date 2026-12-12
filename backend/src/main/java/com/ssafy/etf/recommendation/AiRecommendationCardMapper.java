package com.ssafy.etf.recommendation;

import java.util.Collection;
import java.util.List;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

/** AI 추천 카드 후보와 구성종목 조회. SQL은 {@code mapper/AiRecommendationCardMapper.xml}에 있다. */
@Mapper
public interface AiRecommendationCardMapper {

	/** 상장 ETF 전체. 상장폐지 ETF는 읽지 않는다 (MVP-L06) */
	List<AiRecommendationCardCandidate> findCandidates();

	/** 종목별로 현금·파생을 뺀 구성종목을 종목코드·순위 순으로 읽는다 */
	List<AiRecommendationCardHolding> findHoldings(
		@Param("tickers")
		Collection<String> tickers);
}
