package com.ssafy.etf.updates;

/**
 * 다시 만들기 대상 (data-pipeline.md '해설 ({@code UPDATE_EXPLAIN})'). {@code HIDDEN}·{@code SKIPPED}는 어느 쪽에도 들지 않는다.
 */
public enum UpdateRegeneration {
	/** 지금 프롬프트 버전과 다른 버전으로 만든 LLM 해설 */
	OLD_PROMPT_VERSION,
	/** 기본 문구로 둔 기업 공시 */
	FALLBACK
}
