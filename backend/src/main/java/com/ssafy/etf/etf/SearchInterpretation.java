package com.ssafy.etf.etf;

import java.util.List;
import java.util.stream.Collectors;

/**
 * 자연어 검색어 하나의 LLM 해석 결과 (MVP-L10 보충 해석 조건). 조건 빼기({@code drop})를 적용하기 전 값이다.
 *
 * @param searchIntent ETF를 찾는 검색인지
 * @param conditions 해석 조건. 종류마다 하나이고 {@link SearchConditionKey} 순서다. {@code OTHER}면 비어 있다
 * @param remainingText 남은 검색어. 해석 조건으로 바꾼 말과 군말을 뺀 나머지이고 비어 있을 수 있다. 응답과 로그에 담지 않는다
 */
public record SearchInterpretation(SearchIntent searchIntent, List<SearchCondition> conditions,
	String remainingText) {

	public SearchInterpretation {
		conditions = List.copyOf(conditions);
	}

	/** 남은 검색어가 빈 문자열이 아니면 남은 의미가 있다 */
	public boolean hasRemainingMeaning() {
		return !remainingText.isEmpty();
	}

	/** 같은 해석이면 같은 문자열. interpretationKey를 만들 때 쓴다 */
	String canonical() {
		return searchIntent + "|" + conditions.stream().map(SearchCondition::canonical)
			.collect(Collectors.joining(",")) + "|" + remainingText;
	}
}
