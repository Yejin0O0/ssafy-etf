package com.ssafy.etf.riskprofile;

import static com.ssafy.etf.global.exception.ProblemResponse.*;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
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

	private static final String MY_RESULT = "계정에 저장된 최신 결과를 준다. 위험 한도와 근거 문장은 유형·투자 기간으로 다시 만들고, "
		+ "저장된 문항 버전이 지금과 다르면 근거 문장은 null이다. 결과가 없으면 RISK_PROFILE_RESULT_NOT_FOUND(FE는 '결과 없음'으로 다룬다)";

	private static final String CLAIM = "비회원 임시 결과(resultId)를 계정 결과로 옮긴다(결과 이전). 결과 값은 받지 않는다. "
		+ "expectedVersion은 사용자가 확인한 계정 결과의 version(없었으면 null)이고, 그사이 바뀌었으면 덮어쓰지 않는다. "
		+ "완료 시각은 비교하지 않는다. 같은 회원이 이미 옮긴 resultId를 다시 보내면 지금 계정 결과를 그대로 준다";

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

	@Operation(operationId = "getMyRiskProfileResult", summary = "내 투자 성향 테스트 결과 조회", description = MY_RESULT)
	@SecurityRequirement(name = OpenApiConfig.BEARER_AUTH)
	// @formatter:off (오류 응답 명세가 한 줄 120자를 넘는다)
	@ApiResponse(responseCode = "200", description = "조회 성공")
	@ApiResponse(responseCode = "401", description = "UNAUTHORIZED, AUTH_TOKEN_EXPIRED, AUTH_TOKEN_INVALID",
		content = @Content(mediaType = MEDIA_TYPE, schema = @Schema(implementation = ProblemResponse.class)))
	@ApiResponse(responseCode = "404", description = "RISK_PROFILE_RESULT_NOT_FOUND, MEMBER_NOT_FOUND",
		content = @Content(mediaType = MEDIA_TYPE, schema = @Schema(implementation = ProblemResponse.class)))
	// @formatter:on
	@GetMapping("/api/v1/members/me/risk-profile-result")
	public RiskProfileMemberResultResponse getMine(
		@Parameter(hidden = true)
		@AuthenticationPrincipal
		AuthenticatedMember member) {
		return RiskProfileMemberResultResponse.from(riskProfileResultService.getMemberResult(member.memberId()));
	}

	@Operation(operationId = "claimRiskProfileGuestResult", summary = "비회원 테스트 결과 계정 이전", description = CLAIM)
	@SecurityRequirement(name = OpenApiConfig.BEARER_AUTH)
	// @formatter:off (오류 응답 명세가 한 줄 120자를 넘는다)
	@ApiResponse(responseCode = "200", description = "이전 성공 (같은 회원의 재요청이면 지금 계정 결과)")
	@ApiResponse(responseCode = "400", description = "INVALID_INPUT, MALFORMED_REQUEST",
		content = @Content(mediaType = MEDIA_TYPE, schema = @Schema(implementation = ProblemResponse.class)))
	@ApiResponse(responseCode = "401", description = "UNAUTHORIZED, AUTH_TOKEN_EXPIRED, AUTH_TOKEN_INVALID",
		content = @Content(mediaType = MEDIA_TYPE, schema = @Schema(implementation = ProblemResponse.class)))
	@ApiResponse(responseCode = "404", description = "MEMBER_NOT_FOUND",
		content = @Content(mediaType = MEDIA_TYPE, schema = @Schema(implementation = ProblemResponse.class)))
	@ApiResponse(responseCode = "409", description = "RISK_PROFILE_RESULT_VERSION_CHANGED",
		content = @Content(mediaType = MEDIA_TYPE, schema = @Schema(implementation = ProblemResponse.class)))
	@ApiResponse(responseCode = "410", description = "RISK_PROFILE_GUEST_RESULT_UNAVAILABLE (없음·만료·다른 계정이 이전함)",
		content = @Content(mediaType = MEDIA_TYPE, schema = @Schema(implementation = ProblemResponse.class)))
	// @formatter:on
	@PostMapping("/api/v1/members/me/risk-profile-result/claim")
	public RiskProfileMemberResultResponse claim(
		@Parameter(hidden = true)
		@AuthenticationPrincipal
		AuthenticatedMember member,
		@Valid
		@RequestBody
		RiskProfileClaimRequest request) {
		return RiskProfileMemberResultResponse.from(riskProfileResultService.claimGuestResult(member.memberId(),
			request.resultId(), request.expectedVersion()));
	}
}
