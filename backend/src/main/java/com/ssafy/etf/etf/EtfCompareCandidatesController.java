package com.ssafy.etf.etf;

import static com.ssafy.etf.global.exception.ProblemResponse.*;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

import com.ssafy.etf.global.exception.ProblemResponse;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;

@Tag(name = "etf")
@RestController
public class EtfCompareCandidatesController {

	private final EtfCompareCandidatesService service;

	public EtfCompareCandidatesController(EtfCompareCandidatesService service) {
		this.service = service;
	}

	// @formatter:off (오류 응답 명세가 한 줄 120자를 넘는다)
	@Operation(operationId = "getEtfCompareCandidates", summary = "비교 후보 ETF 조회",
		description = "같은 지수 ETF와 주요 종목 겹침 ETF를 각 최대 3개 준다(CMP-03). 공개 데이터만 읽는다. "
			+ "상장폐지 ETF가 기준이면 두 목록 모두 빈 배열이다")
	@ApiResponse(responseCode = "200", description = "조회 성공")
	@ApiResponse(responseCode = "404", description = "ETF_NOT_FOUND(없는 종목코드)",
		content = @Content(mediaType = MEDIA_TYPE, schema = @Schema(implementation = ProblemResponse.class)))
	// @formatter:on
	@GetMapping("/api/v1/etfs/{ticker}/compare-candidates")
	public EtfCompareCandidatesResponse get(
		@PathVariable
		String ticker) {
		return service.get(ticker);
	}
}
