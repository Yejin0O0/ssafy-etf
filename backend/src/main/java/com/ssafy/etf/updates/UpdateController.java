package com.ssafy.etf.updates;

import static com.ssafy.etf.global.exception.ProblemResponse.*;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

import com.ssafy.etf.auth.AuthenticatedMember;
import com.ssafy.etf.global.exception.ProblemResponse;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;

/**
 * ETF 소식 조회 (UPD-01~05). 둘 다 인증 선택이다(API 규약 9절).
 */
@Tag(name = "updates")
@RestController
public class UpdateController {

	private final UpdateQueryService queryService;

	public UpdateController(UpdateQueryService queryService) {
		this.queryService = queryService;
	}

	// @formatter:off (설명과 오류 응답 명세가 한 줄 120자를 넘는다)
	@Operation(operationId = "getUpdates", summary = "ETF 소식 화면",
		description = "인증 선택이다(UPD-01~04). 기준 시각, 상단 카드, 내 관심 ETF 소식(비회원은 null), 최근 7일 전체 소식을 한 번에 준다. "
			+ "전체 소식은 페이지가 없고 FE가 받은 줄을 10줄씩 펼친다(API 규약 3절). 요청 중에 외부 API와 LLM을 부르지 않는다")
	@ApiResponse(responseCode = "200", description = "조회 성공")
	@ApiResponse(responseCode = "401", description = "AUTH_TOKEN_EXPIRED, AUTH_TOKEN_INVALID(토큰을 보냈을 때만)",
		content = @Content(mediaType = MEDIA_TYPE, schema = @Schema(implementation = ProblemResponse.class)))
	// @formatter:on
	@GetMapping("/api/v1/updates")
	public UpdatesResponse getUpdates(
		@Parameter(hidden = true)
		@AuthenticationPrincipal
		AuthenticatedMember member) {
		return queryService.getUpdates(member == null ? null : member.memberId());
	}

	// @formatter:off (설명과 오류 응답 명세가 한 줄 120자를 넘는다)
	@Operation(operationId = "getUpdate", summary = "소식 상세",
		description = "인증 선택이다(UPD-05). 관련 ETF 정보의 관심 ETF 부분만 회원에 따라 달라진다. 7일이 지난 소식과 정정된 원 공시도 "
			+ "ID로 열 수 있다. 근거 펼치기에는 근거문장만 주고 원문 발췌는 주지 않는다")
	@ApiResponse(responseCode = "200", description = "조회 성공")
	@ApiResponse(responseCode = "401", description = "AUTH_TOKEN_EXPIRED, AUTH_TOKEN_INVALID(토큰을 보냈을 때만)",
		content = @Content(mediaType = MEDIA_TYPE, schema = @Schema(implementation = ProblemResponse.class)))
	@ApiResponse(responseCode = "404", description = "UPDATE_NOT_FOUND(없는 ID, 숨김, 해설 대기, 지난 수집. 이유를 구분하지 않는다)",
		content = @Content(mediaType = MEDIA_TYPE, schema = @Schema(implementation = ProblemResponse.class)))
	// @formatter:on
	@GetMapping("/api/v1/updates/{updateId}")
	public UpdateDetailResponse getUpdate(
		@Parameter(hidden = true)
		@AuthenticationPrincipal
		AuthenticatedMember member,
		@Parameter(description = "소식 ID", example = "1")
		@PathVariable
		long updateId) {
		return queryService.getUpdate(updateId, member == null ? null : member.memberId());
	}
}
