package com.ssafy.etf.etf;

/** 자연어 검색 해석(GMS LLM 호출)이 실패했다. 메시지에 검색어·응답 본문·API 키를 넣지 않는다. */
public class SearchInterpretationFailedException extends RuntimeException {

	public SearchInterpretationFailedException(String message) {
		super(message);
	}

	public SearchInterpretationFailedException(String message, Throwable cause) {
		super(message, cause);
	}
}
