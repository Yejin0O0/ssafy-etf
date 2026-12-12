package com.ssafy.etf.recommendation;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * 임베딩 API 설정 (ADR 0024). 값은 환경변수 {@code GMS_BASE_URL}·{@code EMBEDDING_MODEL}·{@code GMS_API_KEY}로 넣는다. 주소와 키는
 * 코드·Git에 두지 않는다. 주소를 설정으로 두어 OpenAI 직접 호출로 바꿀 때 코드를 고치지 않는다.
 *
 * @param baseUrl OpenAI 호환 API 주소. {@code /embeddings}를 붙여 부른다. HTTPS만 쓴다(같은 PC 주소만 HTTP 허용). 비어 있거나
 *        조건에 맞지 않으면 호출하지 않고 실패로 처리한다
 * @param model 임베딩 모델. 저장한 벡터에 함께 적는다
 * @param dimensions 모델이 돌려주는 벡터 차원. 다르면 실패로 처리해 기존 임베딩을 덮어쓰지 않는다. 모델을 바꾸면 함께 바꾼다
 * @param apiKey API 키. 비어 있으면 호출하지 않고 실패로 처리한다
 */
@ConfigurationProperties("etf.embedding")
public record EtfEmbeddingProperties(
	@DefaultValue("") String baseUrl,
	@DefaultValue("text-embedding-3-small") String model,
	@DefaultValue("1536") int dimensions,
	@DefaultValue("") String apiKey) {

	@Override
	public String toString() {
		return "EtfEmbeddingProperties[model=" + model + ", dimensions=" + dimensions + "]";
	}
}
