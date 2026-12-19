package com.ssafy.etf.updates;

import java.util.List;

/**
 * 템플릿으로 만든 해설({@code update_explanation.content}, updates-content.md 2·3·5절). LLM 해설과 같은 JSON 모양을 쓴다. 템플릿 항목은
 * 원문 근거문장이 없어 {@code evidence}가 {@code null}이다.
 *
 * @param summary 한줄요약
 * @param items 항목. 템플릿에 항목이 없으면 비어 있다
 * @param terms 용어 풀이
 */
public record TemplateExplanation(String summary, List<Item> items, List<Term> terms) {

	public TemplateExplanation {
		items = List.copyOf(items);
		terms = List.copyOf(terms);
	}

	public record Item(String sentence, String evidence) {

		public static Item of(String sentence) {
			return new Item(sentence, null);
		}
	}

	public record Term(String term, String description) {
	}
}
