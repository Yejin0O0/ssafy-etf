package com.ssafy.etf.etf;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * 자연어 검색 설정 (MVP-L10, ADR 0036). GMS 주소와 키는 임베딩 설정({@code etf.embedding})을 같이 쓴다.
 *
 * @param llmModel 검색어를 해석할 GMS LLM 모델
 * @param similarityThreshold 필터 조건 없이 남은 검색어의 유사도만으로 좁힐 때 남길 최소 유사도. 표본 검색어로 정했다(MVP-L10)
 */
@ConfigurationProperties("etf.search")
public record EtfSearchProperties(
	@DefaultValue("gpt-4.1-mini") String llmModel,
	@DefaultValue("0.35") double similarityThreshold) {
}
