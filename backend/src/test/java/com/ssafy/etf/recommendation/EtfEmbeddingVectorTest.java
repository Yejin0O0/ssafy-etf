package com.ssafy.etf.recommendation;

import static org.assertj.core.api.Assertions.*;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** 임베딩 벡터 저장 형식: float32 배열(little-endian) (V5 마이그레이션 etf_embedding.vector). */
class EtfEmbeddingVectorTest {

	@Test
	@DisplayName("float마다 4바이트 little-endian으로 바꾸고, 다시 읽으면 같은 벡터다")
	void encodesAsLittleEndianFloat32AndDecodesBack() {
		float[] vector = {1.0f, -0.5f, 0.125f};

		byte[] bytes = EtfEmbeddingVector.toBytes(vector);

		assertThat(bytes).hasSize(12).startsWith(0x00, 0x00, (byte)0x80, 0x3F);
		assertThat(EtfEmbeddingVector.fromBytes(bytes)).containsExactly(vector);
	}

	@Test
	@DisplayName("길이가 4의 배수가 아니면 벡터로 읽지 않는다")
	void rejectsBytesNotMultipleOfFour() {
		assertThatThrownBy(() -> EtfEmbeddingVector.fromBytes(new byte[] {1, 2, 3}))
			.isInstanceOf(IllegalArgumentException.class);
	}
}
