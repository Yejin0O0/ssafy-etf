package com.ssafy.etf.recommendation;

/** 임베딩 API 호출 실패. 배치는 이 ETF를 실패로 기록하고 다음 ETF로 넘어간다 (MVP-L09). 메시지에 API 키를 넣지 않는다. */
public class EmbeddingFailedException extends RuntimeException {

	public EmbeddingFailedException(String message) {
		super(message);
	}

	public EmbeddingFailedException(String message, Throwable cause) {
		super(message, cause);
	}
}
