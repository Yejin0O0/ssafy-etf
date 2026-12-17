package com.ssafy.etf.etf;

import java.util.List;

/** 자연어 검색어를 해석 조건으로 바꾼다 (MVP-L10, ADR 0036). 테스트에서는 대역으로 바꾼다. */
public interface SearchInterpreter {

	/**
	 * @param text 정규화하기 전 검색어 원문(앞뒤 공백만 뺐다)
	 * @param issuers 상장 ETF의 운용사 이름. 운용사 조건은 이 중 하나로만 받는다
	 * @throws SearchInterpretationFailedException 호출이 실패했거나 시간 안에 응답하지 않았거나 응답을 읽을 수 없을 때
	 */
	SearchInterpretation interpret(String text, List<String> issuers);
}
