package com.ssafy.etf.updates;

import java.util.List;

/**
 * 소식 해설 내용 (updates-content.md 5절 해설 JSON 스키마). {@code update_explanation.content}에 이 모양 그대로 저장한다.
 *
 * @param summary 한줄요약
 * @param items 항목. 검사를 통과한 것만 남긴다
 * @param terms 용어 풀이
 */
public record UpdateExplanation(String summary, List<Item> items, List<Term> terms) {

	public UpdateExplanation {
		items = List.copyOf(items);
		terms = List.copyOf(terms);
	}

	/**
	 * @param sentence 원문 사실을 풀어 쓴 한 문장
	 * @param evidence 근거문장. 원문 발췌에 그대로 있는 문장
	 */
	public record Item(String sentence, String evidence) {
	}

	public record Term(String term, String description) {
	}
}
