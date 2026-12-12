package com.ssafy.etf.recommendation;

import static org.assertj.core.api.Assertions.*;

import java.math.BigDecimal;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/** 유사도 점수 (MVP-L04, Issue #163). */
class SimilarityScoreTest {

	@ParameterizedTest(name = "코사인 유사도 {0} → {1}")
	@CsvSource({"-1, 0", "0, 0.5", "1, 1", "0.5, 0.75"})
	@DisplayName("유사도 점수는 (코사인 유사도 + 1) ÷ 2다")
	void convertsCosineToZeroToOne(double cosine, String expected) {
		assertThat(SimilarityScore.fromCosine(cosine).value()).isEqualByComparingTo(new BigDecimal(expected));
	}

	@Test
	@DisplayName("부동소수 오차로 코사인 유사도가 -1~1을 조금 넘어도 점수는 0~1 안에 있다")
	void clampsFloatingPointOverflow() {
		assertThat(SimilarityScore.fromCosine(1.0000001).value()).isEqualByComparingTo(BigDecimal.ONE);
		assertThat(SimilarityScore.fromCosine(-1.0000001).value()).isEqualByComparingTo(BigDecimal.ZERO);
	}

	@Test
	@DisplayName("같은 방향의 벡터는 크기가 달라도 코사인 유사도가 1이고, 반대 방향이면 -1이다")
	void cosineIgnoresLength() {
		float[] unit = EtfEmbeddingIndex.normalize(new float[] {3f, 4f});

		assertThat(SimilarityScore.cosine(unit, EtfEmbeddingIndex.normalize(new float[] {6f, 8f}))).isCloseTo(1.0,
			within(1e-6));
		assertThat(SimilarityScore.cosine(unit, EtfEmbeddingIndex.normalize(new float[] {-3f, -4f}))).isCloseTo(-1.0,
			within(1e-6));
	}

	@Test
	@DisplayName("차원이 다른 벡터는 비교하지 않는다")
	void rejectsDifferentDimensions() {
		assertThatIllegalArgumentException().isThrownBy(
			() -> SimilarityScore.cosine(new float[] {1f, 0f}, new float[] {1f}));
	}
}
