package com.ssafy.etf.recommendation;

/** 저장된 임베딩을 만든 입력 텍스트의 해시와 모델. 재생성할지 정할 때 쓴다 (MVP-L09). */
public record EtfEmbeddingState(String ticker, String textHash, String model) {
}
