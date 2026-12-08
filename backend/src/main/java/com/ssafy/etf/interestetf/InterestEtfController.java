package com.ssafy.etf.interestetf;

import static com.ssafy.etf.global.exception.ProblemResponse.*;

import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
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

@Tag(name = "interest-etf")
@RestController
@SecurityRequirement(name = OpenApiConfig.BEARER_AUTH)
public class InterestEtfController {

	private static final String PATH = "/api/v1/members/me/interest-etfs/{ticker}";
	private static final String LIST_PATH = "/api/v1/members/me/interest-etfs";

	private final InterestEtfService interestEtfService;

	public InterestEtfController(InterestEtfService interestEtfService) {
		this.interestEtfService = interestEtfService;
	}

	@Operation(operationId = "listInterestEtfs", summary = "관심 ETF 목록 조회", description = "상장폐지는 뒤에 둔다")
	// @formatter:off (오류 응답 명세가 한 줄 120자를 넘는다)
	@ApiResponse(responseCode = "200", description = "조회 성공")
	@ApiResponse(responseCode = "401", description = "UNAUTHORIZED, AUTH_TOKEN_EXPIRED, AUTH_TOKEN_INVALID",
		content = @Content(mediaType = MEDIA_TYPE, schema = @Schema(implementation = ProblemResponse.class)))
	// @formatter:on
	@GetMapping(LIST_PATH)
	public InterestEtfListResponse list(
		@Parameter(hidden = true)
		@AuthenticationPrincipal
		AuthenticatedMember member) {
		return interestEtfService.list(member.memberId());
	}

	@Operation(summary = "관심 ETF 추가", description = "이미 담겨 있으면 처음 찜한 시각 그대로 성공한다. 상장폐지 ETF도 추가할 수 있다")
	// @formatter:off (오류 응답 명세가 한 줄 120자를 넘는다)
	@ApiResponse(responseCode = "200", description = "추가 성공 (이미 담겨 있어도 성공)")
	@ApiResponse(responseCode = "401", description = "UNAUTHORIZED, AUTH_TOKEN_EXPIRED, AUTH_TOKEN_INVALID",
		content = @Content(mediaType = MEDIA_TYPE, schema = @Schema(implementation = ProblemResponse.class)))
	@ApiResponse(responseCode = "404", description = "ETF_NOT_FOUND, MEMBER_NOT_FOUND",
		content = @Content(mediaType = MEDIA_TYPE, schema = @Schema(implementation = ProblemResponse.class)))
	@ApiResponse(responseCode = "409", description = "INTEREST_ETF_LIMIT_EXCEEDED",
		content = @Content(mediaType = MEDIA_TYPE, schema = @Schema(implementation = ProblemResponse.class)))
	// @formatter:on
	@PutMapping(PATH)
	public InterestEtfResponse add(
		@Parameter(hidden = true)
		@AuthenticationPrincipal
		AuthenticatedMember member,
		@Parameter(description = "종목코드 6자리", example = "005930")
		@PathVariable
		String ticker) {
		return InterestEtfResponse.from(interestEtfService.add(member.memberId(), ticker));
	}

	@Operation(summary = "관심 ETF 해제", description = "담겨 있지 않아도 성공한다")
	// @formatter:off
	@ApiResponse(responseCode = "204", description = "해제 성공 (담겨 있지 않아도 성공)")
	@ApiResponse(responseCode = "401", description = "UNAUTHORIZED, AUTH_TOKEN_EXPIRED, AUTH_TOKEN_INVALID",
		content = @Content(mediaType = MEDIA_TYPE, schema = @Schema(implementation = ProblemResponse.class)))
	@ApiResponse(responseCode = "404", description = "ETF_NOT_FOUND, MEMBER_NOT_FOUND",
		content = @Content(mediaType = MEDIA_TYPE, schema = @Schema(implementation = ProblemResponse.class)))
	// @formatter:on
	@DeleteMapping(PATH)
	public ResponseEntity<Void> remove(
		@Parameter(hidden = true)
		@AuthenticationPrincipal
		AuthenticatedMember member,
		@Parameter(description = "종목코드 6자리", example = "005930")
		@PathVariable
		String ticker) {
		interestEtfService.remove(member.memberId(), ticker);
		return ResponseEntity.noContent().build();
	}
}
