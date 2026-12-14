package com.ssafy.etf.datacollect;

import static com.ssafy.etf.global.exception.ProblemResponse.*;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;

import com.ssafy.etf.global.config.OpenApiConfig;
import com.ssafy.etf.global.exception.ProblemResponse;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;

/**
 * 배치 수동 갱신과 상태 조회 (data-pipeline.md 실행 방식과 일상 수집, Issue #240). ADMIN만 부른다(보안 설정 {@code /api/v1/admin/**}).
 * 실행은 접수만 하고 뒤에서 돈다. 목표 거래일은 받지 않는다.
 */
@Tag(name = "admin")
@RestController
public class AdminBatchController {

	private static final String RUN_NOTE = " 목표 거래일은 받지 않고 요청 시점(한국 시각)의 직전 거래일로 정한다. 다른 배치가 돌고 있으면 시작하지 않고 "
		+ "200에 accepted=false와 지금 돌고 있는 실행을 준다. ADMIN만 부른다";
	private static final String DAILY_RUN_DESCRIPTION = "누락분 채우기 → KRX → ETFro → 위험 수준 계산 → 공개를 뒤에서 실행한다. "
		+ "이미 성공한 수집은 건너뛰고, 위험 수준은 공개 전이면 다시 계산한다." + RUN_NOTE;
	private static final String INITIAL_LOAD_DESCRIPTION = "운영 중 20거래일보다 오래된 빈 날을 채우려고 시세 이력 초기 적재를 뒤에서 실행한다. "
		+ "성공한 날은 건너뛰지만 도는 동안 일상 수집이 밀린다. 진행은 INITIAL_LOAD, 기준일별 결과는 KRX_BACKFILL 이력에 남는다." + RUN_NOTE;
	private static final String STATUS_DESCRIPTION = "목표 거래일의 작업별 상태·실패 사유, 공개·임베딩 상태, 데이터 지연 여부, 지금 도는 실행을 준다. "
		+ "개별 작업이 성공해도 publish가 SUCCESS가 아니면 전체 성공이 아니다. 공개 기록이 없으면 WAITING이다. ADMIN만 부른다";

	private final BatchRunRequestService requestService;
	private final BatchStatusService statusService;

	public AdminBatchController(BatchRunRequestService requestService, BatchStatusService statusService) {
		this.requestService = requestService;
		this.statusService = statusService;
	}

	@Operation(operationId = "requestDailyCollection", summary = "일상 수집 수동 실행 요청", description = DAILY_RUN_DESCRIPTION)
	@SecurityRequirement(name = OpenApiConfig.BEARER_AUTH)
	// @formatter:off (오류 응답 명세가 한 줄 120자를 넘는다)
	@ApiResponse(responseCode = "202", description = "접수. 실행은 뒤에서 진행된다")
	@ApiResponse(responseCode = "200", description = "다른 배치가 실행 중이라 시작하지 않음(accepted=false)")
	@ApiResponse(responseCode = "401", description = "UNAUTHORIZED, AUTH_TOKEN_EXPIRED, AUTH_TOKEN_INVALID",
		content = @Content(mediaType = MEDIA_TYPE, schema = @Schema(implementation = ProblemResponse.class)))
	@ApiResponse(responseCode = "403", description = "FORBIDDEN",
		content = @Content(mediaType = MEDIA_TYPE, schema = @Schema(implementation = ProblemResponse.class)))
	// @formatter:on
	@PostMapping("/api/v1/admin/batch/daily-runs")
	public ResponseEntity<BatchRunRequestResponse> requestDailyCollection() {
		return toResponse(requestService.requestDailyCollection());
	}

	@Operation(operationId = "requestInitialLoad", summary = "초기 적재 수동 실행 요청", description = INITIAL_LOAD_DESCRIPTION)
	@SecurityRequirement(name = OpenApiConfig.BEARER_AUTH)
	// @formatter:off (오류 응답 명세가 한 줄 120자를 넘는다)
	@ApiResponse(responseCode = "202", description = "접수. 적재는 뒤에서 진행된다")
	@ApiResponse(responseCode = "200", description = "다른 배치가 실행 중이라 시작하지 않음(accepted=false)")
	@ApiResponse(responseCode = "401", description = "UNAUTHORIZED, AUTH_TOKEN_EXPIRED, AUTH_TOKEN_INVALID",
		content = @Content(mediaType = MEDIA_TYPE, schema = @Schema(implementation = ProblemResponse.class)))
	@ApiResponse(responseCode = "403", description = "FORBIDDEN",
		content = @Content(mediaType = MEDIA_TYPE, schema = @Schema(implementation = ProblemResponse.class)))
	// @formatter:on
	@PostMapping("/api/v1/admin/batch/initial-loads")
	public ResponseEntity<BatchRunRequestResponse> requestInitialLoad() {
		return toResponse(requestService.requestInitialLoad());
	}

	@Operation(operationId = "getBatchStatus", summary = "배치 상태 조회", description = STATUS_DESCRIPTION)
	@SecurityRequirement(name = OpenApiConfig.BEARER_AUTH)
	// @formatter:off (오류 응답 명세가 한 줄 120자를 넘는다)
	@ApiResponse(responseCode = "200", description = "조회 성공")
	@ApiResponse(responseCode = "401", description = "UNAUTHORIZED, AUTH_TOKEN_EXPIRED, AUTH_TOKEN_INVALID",
		content = @Content(mediaType = MEDIA_TYPE, schema = @Schema(implementation = ProblemResponse.class)))
	@ApiResponse(responseCode = "403", description = "FORBIDDEN",
		content = @Content(mediaType = MEDIA_TYPE, schema = @Schema(implementation = ProblemResponse.class)))
	// @formatter:on
	@GetMapping("/api/v1/admin/batch/status")
	public BatchStatusResponse getStatus() {
		return statusService.status();
	}

	private static ResponseEntity<BatchRunRequestResponse> toResponse(BatchRunRequestResponse response) {
		return ResponseEntity.status(response.accepted() ? HttpStatus.ACCEPTED : HttpStatus.OK).body(response);
	}
}
