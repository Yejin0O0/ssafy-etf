package com.ssafy.etf.evaluation;

import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.media.Schema.RequiredMode;

/**
 * ETF 평가 결과 (MVP-D09). 조회와 평가 요청의 응답이 같다. 공개 상세 응답과 나눈 것은 회원별 값(myRating)이 섞이면 공개 응답을 캐시할 수
 * 없어서다.
 *
 * @param totalCount 평가 수 N. 실제 평가에 시연용 예시 평가를 더한 값
 * @param likeCount 좋아요 수. 실제 평가에 시연용 예시 평가를 더한 값
 * @param demoIncluded 시연용 예시 평가가 들어 있는지
 * @param myRating 로그인한 회원의 평가. 평가가 없거나 비회원이면 null
 */
public record EtfRatingResponse(
	@Schema(requiredMode = RequiredMode.REQUIRED, description = "평가 수. 시연용 예시 평가 포함") int totalCount,
	@Schema(requiredMode = RequiredMode.REQUIRED, description = "좋아요 수. 시연용 예시 평가 포함") int likeCount,
	@Schema(requiredMode = RequiredMode.REQUIRED, description = "시연용 예시 평가가 들어 있는지") boolean demoIncluded,
	@Schema(requiredMode = RequiredMode.REQUIRED, nullable = true, description = "내 평가. 없으면 null") EtfRating myRating) {
}
