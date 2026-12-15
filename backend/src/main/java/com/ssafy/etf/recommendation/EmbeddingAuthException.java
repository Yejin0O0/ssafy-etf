package com.ssafy.etf.recommendation;

/**
 * 임베딩 API의 인증·요청 오류(401·403)나 키·주소 미설정 (data-pipeline.md 재시도 표 ③). 키를 고치기 전에는 어느 종목도 만들 수 없으므로 배치는 남은
 * 종목을 부르지 않고 작업을 멈춘다. 메시지에 API 키를 넣지 않는다.
 */
public class EmbeddingAuthException extends EmbeddingFailedException {

	public EmbeddingAuthException(String message) {
		super(message);
	}

	public EmbeddingAuthException(String message, Throwable cause) {
		super(message, cause);
	}
}
