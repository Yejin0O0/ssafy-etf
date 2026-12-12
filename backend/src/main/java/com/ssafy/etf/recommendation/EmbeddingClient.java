package com.ssafy.etf.recommendation;

/** 텍스트 하나를 임베딩 벡터로 바꾼다 (ADR 0024). 테스트에서는 대역으로 바꾼다. */
public interface EmbeddingClient {

	/**
	 * @throws EmbeddingFailedException 호출에 실패했거나 응답에 벡터가 없을 때
	 */
	float[] embed(String text);

	/** 벡터를 만든 모델 이름. 모델이 다른 벡터끼리는 비교하지 않는다 */
	String model();
}
