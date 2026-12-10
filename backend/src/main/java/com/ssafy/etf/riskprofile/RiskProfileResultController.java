package com.ssafy.etf.riskprofile;

import static com.ssafy.etf.global.exception.ProblemResponse.*;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.ssafy.etf.auth.AuthenticatedMember;
import com.ssafy.etf.global.config.OpenApiConfig;
import com.ssafy.etf.global.exception.ProblemResponse;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;

@Tag(name = "risk-profile")
@RestController
@Validated
public class RiskProfileResultController {

	private static final String DESCRIPTION = "답을 채점해 유형·추천 조건·축별 판정을 돌려주고 응답 로그와 결과를 저장한다. 인증 선택: "
		+ "토큰이 없으면 비회원(임시 결과와 resultId), 있으면 회원 결과를 덮어쓴다. 같은 시도 ID·같은 답을 다시 보내면 첫 결과를 그대로 준다";

	private static final String CONFLICT = "RISK_PROFILE_QUESTION_VERSION_CHANGED, RISK_PROFILE_ATTEMPT_CONFLICT";

	private final RiskProfileResultService riskProfileResultService;

	public RiskProfileResultController(RiskProfileResultService riskProfileResultService) {
		this.riskProfileResultService = riskProfileResultService;
	}

	@Operation(operationId = "submitRiskProfileResult", summary = "투자 성향 테스트 제출·채점", description = DESCRIPTION)
	@SecurityRequirement(name = OpenApiConfig.BEARER_AUTH)
	// @formatter:off (오류 응답 명세가 한 줄 120자를 넘는다)
	@ApiResponse(responseCode = "201", description = "채점 성공 (같은 시도의 재전송이면 첫 결과)")
	@ApiResponse(responseCode = "400", description = "INVALID_INPUT, MALFORMED_REQUEST",
		content = @Content(mediaType = MEDIA_TYPE, schema = @Schema(implementation = ProblemResponse.class)))
	@ApiResponse(responseCode = "401", description = "AUTH_TOKEN_EXPIRED, AUTH_TOKEN_INVALID",
		content = @Content(mediaType = MEDIA_TYPE, schema = @Schema(implementation = ProblemResponse.class)))
	@ApiResponse(responseCode = "409", description = CONFLICT,
		content = @Content(mediaType = MEDIA_TYPE, schema = @Schema(implementation = ProblemResponse.class)))
	@ApiResponse(responseCode = "410", description = "RISK_PROFILE_ATTEMPT_EXPIRED",
		content = @Content(mediaType = MEDIA_TYPE, schema = @Schema(implementation = ProblemResponse.class)))
	// @formatter:on
	@PostMapping("/api/v1/risk-profiles/results")
	@ResponseStatus(HttpStatus.CREATED)
	public RiskProfileResultResponse submit(
		@Parameter(hidden = true)
		@AuthenticationPrincipal
		AuthenticatedMember member,
		@Valid
		@RequestBody
		RiskProfileResultSubmitRequest request) {
		Long memberId = member == null ? null : member.memberId();
		return RiskProfileResultResponse.from(riskProfileResultService.submit(memberId, request.toSubmission()));
	}
}
