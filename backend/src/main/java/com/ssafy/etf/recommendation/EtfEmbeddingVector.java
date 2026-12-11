package com.ssafy.etf.recommendation;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;

/** 임베딩 벡터 저장 형식. {@code etf_embedding.vector}는 float32 배열(little-endian)이다 (V5 마이그레이션). */
public final class EtfEmbeddingVector {

	private EtfEmbeddingVector() {
		// 인스턴스를 만들지 않는다
	}

	public static byte[] toBytes(float[] vector) {
		ByteBuffer buffer = ByteBuffer.allocate(vector.length * Float.BYTES).order(ByteOrder.LITTLE_ENDIAN);
		buffer.asFloatBuffer().put(vector);
		return buffer.array();
	}

	/**
	 * @throws IllegalArgumentException 길이가 4의 배수가 아니면
	 */
	public static float[] fromBytes(byte[] bytes) {
		if (bytes.length % Float.BYTES != 0) {
			throw new IllegalArgumentException("임베딩 벡터 길이가 4의 배수가 아니다: " + bytes.length);
		}
		float[] vector = new float[bytes.length / Float.BYTES];
		ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN).asFloatBuffer().get(vector);
		return vector;
	}
}
