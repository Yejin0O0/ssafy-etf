package com.ssafy.etf.recommendation;

import java.time.LocalDateTime;

/**
 * {@code etf_embedding} 한 행. 재생성할 수 있게 입력 텍스트를 함께 보존한다 (ADR 0024).
 *
 * @param vector float32 배열(little-endian). {@link EtfEmbeddingVector}
 */
public record EtfEmbeddingRow(String ticker, byte[] vector, String inputText, String textHash, String model,
	LocalDateTime createdAt) {
}
