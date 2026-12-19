package com.ssafy.etf.updates;

/**
 * 해설할 소식 하나.
 *
 * @param sourceText 원문 발췌. 없으면 {@code null}
 */
public record UpdateExplainTarget(long id, int attemptCount, String sourceText) {
}
