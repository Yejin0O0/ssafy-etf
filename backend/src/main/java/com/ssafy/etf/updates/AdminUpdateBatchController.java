package com.ssafy.etf.updates;

import static com.ssafy.etf.global.exception.ProblemResponse.*;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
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

/**
 * ETF 소식 작업 수동 실행 (data-pipeline.md 'ETF 소식 수집', Issue #346). ADMIN만 부른다(보안 설정 {@code /api/v1/admin/**}).
 * 실행은 접수만 하고 뒤에서 돈다. 소식 작업은 ETF 데이터 작업과 다른 잠금을 써서 일상 수집이 돌고 있어도 시작한다.
 */
@Tag(name = "admin")
@RestController
public class AdminUpdateBatchController {

	private static final String RUN_NOTE = " 다른 ETF 소식 작업이 돌고 있으면 시작하지 않고 200에 accepted=false와 지금 돌고 있는 작업을 준다. "
		+ "결과는 batch_run_log에 남는다. ADMIN만 부른다";
	private static final String SYNC_DESCRIPTION = "DART 고유번호 목록과 SEC 티커–CIK 목록을 받아 기업 연결표를 upsert하고 대상 기업을 판정한다."
		+ RUN_NOTE;
	private static final String COLLECT_DESCRIPTION = "대상 기업을 다시 판정하고 DART 공시 수집 다음 SEC 공시 수집을 뒤에서 실행한다. "
		+ "마지막 성공 날짜부터 이어 받는다. 수집 바로 뒤에 소식 해설을 돈다." + RUN_NOTE;
	private static final String EXPLAIN_DESCRIPTION = "소식 해설을 뒤에서 실행한다. regeneration이 없으면 해설 대기(COLLECTED) 소식을 "
		+ "해설하고, 있으면 그 대상을 시도 횟수 0부터 세어 이 실행에서 최대 3번 다시 만든다. 하루 해설 호출 한도 안에서만 부른다." + RUN_NOTE;
	private static final String BASE_RATE_DESCRIPTION = "ECOS 기준금리 일별 값을 받아 금통위 결정일의 인상·인하·동결 소식을 만든다. "
		+ "처음 한 번은 전체, 그 뒤로는 마지막 성공 날짜부터 이어 받는다." + RUN_NOTE;

	private final UpdateBatchService batchService;

	public AdminUpdateBatchController(UpdateBatchService batchService) {
		this.batchService = batchService;
	}

	@Operation(operationId = "requestUpdateCompanySync", summary = "기업 연결표 동기화 수동 실행", description = SYNC_DESCRIPTION)
	@SecurityRequirement(name = OpenApiConfig.BEARER_AUTH)
	// @formatter:off (오류 응답 명세가 한 줄 120자를 넘는다)
	@ApiResponse(responseCode = "202", description = "접수. 실행은 뒤에서 진행된다")
	@ApiResponse(responseCode = "200", description = "다른 ETF 소식 작업이 실행 중이라 시작하지 않음(accepted=false)")
	@ApiResponse(responseCode = "401", description = "UNAUTHORIZED, AUTH_TOKEN_EXPIRED, AUTH_TOKEN_INVALID",
		content = @Content(mediaType = MEDIA_TYPE, schema = @Schema(implementation = ProblemResponse.class)))
	@ApiResponse(responseCode = "403", description = "FORBIDDEN",
		content = @Content(mediaType = MEDIA_TYPE, schema = @Schema(implementation = ProblemResponse.class)))
	// @formatter:on
	@PostMapping("/api/v1/admin/batch/update-company-syncs")
	public ResponseEntity<UpdateRunRequestResponse> requestCompanySync() {
		return toResponse(UpdateRunRequestResponse.of(batchService.startCompanySync()));
	}

	@Operation(operationId = "requestDisclosureCollection", summary = "공시 수집 수동 실행", description = COLLECT_DESCRIPTION)
	@SecurityRequirement(name = OpenApiConfig.BEARER_AUTH)
	// @formatter:off (오류 응답 명세가 한 줄 120자를 넘는다)
	@ApiResponse(responseCode = "202", description = "접수. 실행은 뒤에서 진행된다")
	@ApiResponse(responseCode = "200", description = "다른 ETF 소식 작업이 실행 중이라 시작하지 않음(accepted=false)")
	@ApiResponse(responseCode = "401", description = "UNAUTHORIZED, AUTH_TOKEN_EXPIRED, AUTH_TOKEN_INVALID",
		content = @Content(mediaType = MEDIA_TYPE, schema = @Schema(implementation = ProblemResponse.class)))
	@ApiResponse(responseCode = "403", description = "FORBIDDEN",
		content = @Content(mediaType = MEDIA_TYPE, schema = @Schema(implementation = ProblemResponse.class)))
	// @formatter:on
	@PostMapping("/api/v1/admin/batch/disclosure-runs")
	public ResponseEntity<UpdateRunRequestResponse> requestDisclosureCollection() {
		return toResponse(UpdateRunRequestResponse.of(batchService.startDisclosureCollection()));
	}

	@Operation(operationId = "requestBaseRateCollection", summary = "기준금리 수동 수집", description = BASE_RATE_DESCRIPTION)
	@SecurityRequirement(name = OpenApiConfig.BEARER_AUTH)
	// @formatter:off (오류 응답 명세가 한 줄 120자를 넘는다)
	@ApiResponse(responseCode = "202", description = "접수. 실행은 뒤에서 진행된다")
	@ApiResponse(responseCode = "200", description = "다른 ETF 소식 작업이 실행 중이라 시작하지 않음(accepted=false)")
	@ApiResponse(responseCode = "401", description = "UNAUTHORIZED, AUTH_TOKEN_EXPIRED, AUTH_TOKEN_INVALID",
		content = @Content(mediaType = MEDIA_TYPE, schema = @Schema(implementation = ProblemResponse.class)))
	@ApiResponse(responseCode = "403", description = "FORBIDDEN",
		content = @Content(mediaType = MEDIA_TYPE, schema = @Schema(implementation = ProblemResponse.class)))
	// @formatter:on
	@PostMapping("/api/v1/admin/batch/base-rate-runs")
	public ResponseEntity<UpdateRunRequestResponse> requestBaseRateCollection() {
		return toResponse(UpdateRunRequestResponse.of(batchService.startBaseRateCollection()));
	}

	@Operation(operationId = "requestUpdateExplanation", summary = "소식 해설 수동 실행", description = EXPLAIN_DESCRIPTION)
	@SecurityRequirement(name = OpenApiConfig.BEARER_AUTH)
	// @formatter:off (오류 응답 명세가 한 줄 120자를 넘는다)
	@ApiResponse(responseCode = "202", description = "접수. 실행은 뒤에서 진행된다")
	@ApiResponse(responseCode = "200", description = "다른 ETF 소식 작업이 실행 중이라 시작하지 않음(accepted=false)")
	@ApiResponse(responseCode = "400", description = "MALFORMED_REQUEST: regeneration 값이 허용값이 아니다",
		content = @Content(mediaType = MEDIA_TYPE, schema = @Schema(implementation = ProblemResponse.class)))
	@ApiResponse(responseCode = "401", description = "UNAUTHORIZED, AUTH_TOKEN_EXPIRED, AUTH_TOKEN_INVALID",
		content = @Content(mediaType = MEDIA_TYPE, schema = @Schema(implementation = ProblemResponse.class)))
	@ApiResponse(responseCode = "403", description = "FORBIDDEN",
		content = @Content(mediaType = MEDIA_TYPE, schema = @Schema(implementation = ProblemResponse.class)))
	// @formatter:on
	@PostMapping("/api/v1/admin/batch/update-explanation-runs")
	public ResponseEntity<UpdateRunRequestResponse> requestExplanation(
		@Parameter(description = "다시 만들기 대상. OLD_PROMPT_VERSION: 지금 프롬프트 버전과 다른 LLM 해설, FALLBACK: 기본 문구로 둔 기업 공시")
		@RequestParam(required = false)
		UpdateRegeneration regeneration) {
		return toResponse(UpdateRunRequestResponse.of(batchService.startExplanation(regeneration)));
	}

	private static ResponseEntity<UpdateRunRequestResponse> toResponse(UpdateRunRequestResponse response) {
		return ResponseEntity.status(response.accepted() ? HttpStatus.ACCEPTED : HttpStatus.OK).body(response);
	}
}
