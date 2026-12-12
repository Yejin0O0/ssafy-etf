package com.ssafy.etf.riskprofile;

import static com.ssafy.etf.global.exception.ProblemResponse.*;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.ssafy.etf.global.exception.ProblemResponse;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;

@Tag(name = "risk-profile")
@RestController
public class RiskProfileEventController {

	private static final String DESCRIPTION = "테스트·공유 흐름의 지표 이벤트를 남긴다(MVP-T11). 비회원도 부르고 토큰은 보지 않는다"
		+ "(회원 ID를 남기지 않음). 같은 시도의 test_start·result_reached를 다시 보내면 새로 남기지 않고 성공이다. "
		+ "FE는 실패해도 화면 흐름을 막지 않는다";

	private final RiskProfileEventService riskProfileEventService;

	public RiskProfileEventController(RiskProfileEventService riskProfileEventService) {
		this.riskProfileEventService = riskProfileEventService;
	}

	@Operation(operationId = "recordRiskProfileEvent", summary = "지표 이벤트 기록", description = DESCRIPTION)
	// @formatter:off (오류 응답 명세가 한 줄 120자를 넘는다)
	@ApiResponse(responseCode = "204", description = "기록 성공 (같은 시도의 재전송이면 새로 남기지 않음)")
	@ApiResponse(responseCode = "400", description = "INVALID_INPUT, MALFORMED_REQUEST",
		content = @Content(mediaType = MEDIA_TYPE, schema = @Schema(implementation = ProblemResponse.class)))
	// @formatter:on
	@PostMapping("/api/v1/risk-profiles/events")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	public void record(
		@Valid
		@RequestBody
		RiskProfileEventRequest request) {
		riskProfileEventService.record(request.toEvent());
	}
}
