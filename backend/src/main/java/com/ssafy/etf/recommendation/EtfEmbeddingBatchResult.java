package com.ssafy.etf.recommendation;

import java.util.List;

/**
 * 임베딩 생성 배치 결과 (MVP-L09). 입력 누락·실패 종목은 임베딩 없음(또는 이전 임베딩 유지) 상태이고, 다음 배치에서 다시 확인한다.
 *
 * @param created 새로 만든 수
 * @param updated 텍스트나 모델이 바뀌어 다시 만든 수
 * @param reused 텍스트가 같아 기존 임베딩을 그대로 둔 수
 * @param missingInput 구성종목명이 없어 만들지 않은 종목
 * @param failed 임베딩 API 호출에 실패한 종목
 */
public record EtfEmbeddingBatchResult(int created, int updated, int reused, List<String> missingInput,
	List<String> failed) {

	public EtfEmbeddingBatchResult {
		missingInput = List.copyOf(missingInput);
		failed = List.copyOf(failed);
	}
}
