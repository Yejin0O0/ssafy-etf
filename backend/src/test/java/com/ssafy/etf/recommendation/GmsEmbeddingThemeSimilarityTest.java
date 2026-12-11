package com.ssafy.etf.recommendation;

import static org.assertj.core.api.Assertions.*;

import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;

/**
 * 같은 테마 ETF의 임베딩 유사도가 다른 테마보다 높은지 실제 모델로 확인한다 (MVP-L09 수용 기준, ADR 0024 "한국어 품질 확인").
 * <p>
 * 외부 API를 부르므로 기본 테스트(CI 포함)에서는 건너뛴다(BE 컨벤션 8절). 시스템 속성 {@code gms.live-test=true}로 실행을 고르고, 환경변수
 * {@code GMS_BASE_URL}과 {@code GMS_API_KEY}를 줄 때만 돈다. 환경변수만 있어서는 돌지 않는다.
 * 실행: {@code GMS_BASE_URL=... GMS_API_KEY=... ./mvnw test -Dtest=GmsEmbeddingThemeSimilarityTest -Dgms.live-test=true}.
 * API 반환 값과 그로 계산한 유사도 값은 출력하지 않는다.
 * 입력은 공개된 지수명·종목명이고 수치는 넣지 않는다.
 */
@EnabledIfSystemProperty(named = "gms.live-test", matches = "true")
@EnabledIfEnvironmentVariable(named = "GMS_BASE_URL", matches = ".+")
@EnabledIfEnvironmentVariable(named = "GMS_API_KEY", matches = ".+")
class GmsEmbeddingThemeSimilarityTest {

	private static final String SEMICONDUCTOR_A = text("KRX 반도체", "삼성전자", "SK하이닉스", "한미반도체", "DB하이텍", "리노공업",
		"이오테크닉스", "원익IPS", "주성엔지니어링", "하나마이크론", "테크윙");
	private static final String SEMICONDUCTOR_B = text("FnGuide 반도체TOP10", "SK하이닉스", "삼성전자", "한미반도체", "리노공업",
		"ISC", "솔브레인", "동진쎄미켐", "HPSP", "이수페타시스", "원익IPS");
	private static final String BANK = text("KRX 은행", "KB금융", "신한지주", "하나금융지주", "우리금융지주", "기업은행", "BNK금융지주",
		"JB금융지주", "DGB금융지주", "카카오뱅크", "제주은행");
	private static final String HEALTHCARE = text("KRX 헬스케어", "삼성바이오로직스", "셀트리온", "유한양행", "한미약품", "SK바이오팜",
		"HLB", "알테오젠", "종근당", "대웅제약", "녹십자");

	@Test
	@DisplayName("반도체 ETF끼리의 유사도가 반도체와 은행·헬스케어 ETF의 유사도보다 높다")
	void sameThemeEtfsAreMoreSimilar() {
		EmbeddingClient client = new GmsEmbeddingClient(new EtfEmbeddingProperties(
			System.getenv("GMS_BASE_URL"),
			Optional.ofNullable(System.getenv("EMBEDDING_MODEL")).orElse("text-embedding-3-small"),
			Optional.ofNullable(System.getenv("EMBEDDING_DIMENSIONS")).map(Integer::parseInt).orElse(1536),
			System.getenv("GMS_API_KEY")));
		float[] semiA = client.embed(SEMICONDUCTOR_A);
		float[] semiB = client.embed(SEMICONDUCTOR_B);
		float[] bank = client.embed(BANK);
		float[] healthcare = client.embed(HEALTHCARE);

		double sameTheme = cosine(semiA, semiB);
		double toBank = cosine(semiA, bank);
		double toHealthcare = cosine(semiA, healthcare);

		assertThat(sameTheme).isGreaterThan(toBank).isGreaterThan(toHealthcare);
	}

	private static String text(String indexName, String... holdingNames) {
		return EtfEmbeddingText.compose(indexName, List.of(holdingNames)).orElseThrow();
	}

	private static double cosine(float[] left, float[] right) {
		double dot = 0;
		double normA = 0;
		double normB = 0;
		for (int i = 0; i < left.length; i++) {
			dot += left[i] * right[i];
			normA += left[i] * left[i];
			normB += right[i] * right[i];
		}
		return dot / (Math.sqrt(normA) * Math.sqrt(normB));
	}
}
