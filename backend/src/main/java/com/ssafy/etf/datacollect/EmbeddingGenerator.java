package com.ssafy.etf.datacollect;

import java.time.LocalDate;

/**
 * 임베딩 작업({@code EMBEDDING})이 부르는 임베딩 생성 (ADR 0024: 생성은 {@code recommendation}, 배치 호출은 {@code datacollect}). 구현은
 * {@code recommendation}에 둔다. 배치가 추천 서비스를 직접 알지 않게 해 도메인 간 Service 순환 의존을 만들지 않는다(BE 컨벤션 5절).
 */
public interface EmbeddingGenerator {

	/**
	 * 임베딩을 만들거나 다시 만들고, 실패 종목을 {@code batch_failed_item}에 남긴다. DB 오류는 작업 실패로 보고 그대로 던진다.
	 *
	 * @param baseDate 이 {@code EMBEDDING} 실행의 목표 거래일. 실패 행의 기준일이다
	 */
	EmbeddingOutcome generate(LocalDate baseDate);
}
