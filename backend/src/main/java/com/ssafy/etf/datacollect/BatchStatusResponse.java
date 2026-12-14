package com.ssafy.etf.datacollect;

import java.time.LocalDate;
import java.util.List;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * 배치 상태 (Issue #240, data-pipeline.md 실행 방식과 일상 수집·성공 기준). 개별 작업 상태와 공개 상태, 임베딩 상태를 따로 보여 준다. 개별 작업이
 * 모두 성공해도 {@code publish}가 {@code SUCCESS}가 아니면 전체 성공이 아니다.
 */
@Schema(description = "배치 상태")
public record BatchStatusResponse(
	@Schema(description = "지금 일상 수집을 요청하면 받을 목표 거래일(요청 시점의 직전 거래일)", example = "2026-12-11") LocalDate targetBaseDate,
	@Schema(description = "기대 기준일. 지연 판단에만 쓴다", example = "2026-12-11") LocalDate expectedBaseDate,
	@Schema(description = "공개 기준일. 공개본이 없으면 null", example = "2026-12-10", nullable = true) LocalDate publishedBaseDate,
	@Schema(description = "데이터 지연 여부. 공개 기준일이 기대 기준일보다 이르거나 공개본이 없으면 true", example = "true") boolean delayed,
	@Schema(description = "지금 공통 실행 잠금을 가진 실행. 없으면 null", nullable = true) BatchRunResponse running,
	@Schema(description = "목표 거래일의 KRX_DAILY, ETFRO_DAILY, RISK_CALC 상태(이 순서)") List<BatchJobStatusResponse> jobs,
	@Schema(description = "목표 거래일의 DAILY_PUBLISH 상태. 전체 성공은 이 값이 SUCCESS일 때만이다") BatchJobStatusResponse publish,
	@Schema(description = "목표 거래일의 EMBEDDING 상태. 공개 성공과 따로 본다") BatchJobStatusResponse embedding,
	@Schema(description = "지금 초기 적재를 요청하면 쓸 적재 시작일의 INITIAL_LOAD 상태. 적재 시작일은 목표 거래일마다 바뀌어, 다른 날 돌린 적재는 WAITING으로 보인다. "
		+ "기준일별 결과는 KRX_BACKFILL 이력에 있다") BatchJobStatusResponse initialLoad) {
}
