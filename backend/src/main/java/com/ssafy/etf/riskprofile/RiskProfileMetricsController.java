package com.ssafy.etf.riskprofile;

import static com.ssafy.etf.global.exception.ProblemResponse.*;

import java.time.LocalDate;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.ssafy.etf.global.config.OpenApiConfig;
import com.ssafy.etf.global.exception.ProblemResponse;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;

@Tag(name = "admin")
@RestController
public class RiskProfileMetricsController {

	private static final String DESCRIPTION = "기간의 테스트 완료율(결과 도달 ÷ 시작)과 공유 전환율(공유 화면에서 온 시작 ÷ 공유 화면 조회)을 "
		+ "준다(MVP-T11 보충). 공유 전환율은 전체·share·copy별이다. 비율은 소수(0.45 = 45%)이고 분모가 0이면 집계 불가로 null이다. "
		+ "이벤트 횟수 기준이고 사람 단위로 묶지 않는다. 이벤트는 90일 보관해, 시작일이 보관 기간보다 앞서면 400이다. ADMIN만 부른다";

	private final RiskProfileMetricsService riskProfileMetricsService;

	public RiskProfileMetricsController(RiskProfileMetricsService riskProfileMetricsService) {
		this.riskProfileMetricsService = riskProfileMetricsService;
	}

	@Operation(operationId = "getRiskProfileMetrics", summary = "테스트 완료율·공유 전환율 조회", description = DESCRIPTION)
	@SecurityRequirement(name = OpenApiConfig.BEARER_AUTH)
	// @formatter:off (오류 응답 명세가 한 줄 120자를 넘는다)
	@ApiResponse(responseCode = "200", description = "조회 성공")
	@ApiResponse(responseCode = "400", description = "INVALID_INPUT, MALFORMED_REQUEST",
		content = @Content(mediaType = MEDIA_TYPE, schema = @Schema(implementation = ProblemResponse.class)))
	@ApiResponse(responseCode = "401", description = "UNAUTHORIZED, AUTH_TOKEN_EXPIRED, AUTH_TOKEN_INVALID",
		content = @Content(mediaType = MEDIA_TYPE, schema = @Schema(implementation = ProblemResponse.class)))
	@ApiResponse(responseCode = "403", description = "FORBIDDEN",
		content = @Content(mediaType = MEDIA_TYPE, schema = @Schema(implementation = ProblemResponse.class)))
	// @formatter:on
	@GetMapping("/api/v1/admin/risk-profile-metrics")
	public RiskProfileMetricsResponse get(
		@Parameter(description = "시작일(한국 날짜, 포함)", example = "2026-12-01")
		@RequestParam
		LocalDate from,
		@Parameter(description = "종료일(한국 날짜, 포함)", example = "2026-12-10")
		@RequestParam
		LocalDate to) {
		return riskProfileMetricsService.calculate(from, to);
	}
}
