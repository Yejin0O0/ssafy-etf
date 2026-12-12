package com.ssafy.etf.recommendation;

/**
 * 유사도 계산에 읽는 임베딩 한 행.
 *
 * @param vector float32 배열(little-endian). {@link EtfEmbeddingVector}
 */
public record EtfEmbeddingVectorRow(String ticker, byte[] vector) {
}
