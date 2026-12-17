package com.ssafy.etf.etf;

import java.util.List;

/**
 * 검색어 하나를 처리한 결과 (MVP-S02·L10). 일반 목록과 AI 추천 카드가 같은 결과로 좁힌다.
 *
 * @param matches 좁힌 ETF와 관련도 순위. {@code null}이면 좁히지 않는다(검색어가 없을 때와 같다)
 * @param interpretation 자연어 검색이면 해석, 종목 검색이면 {@code null}
 */
public record EtfSearchResult(List<EtfSearchMatch> matches, SearchInterpretationResponse interpretation) {

	/** 좁힌 ETF 중 이 종목코드가 있는지. 좁히지 않으면 모두 참이다 */
	public boolean includes(String ticker) {
		return matches == null || matches.stream().anyMatch(match -> match.getTicker().equals(ticker));
	}
}
