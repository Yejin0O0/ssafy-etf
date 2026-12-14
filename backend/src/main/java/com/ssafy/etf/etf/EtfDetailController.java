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
public class EtfDetailController {

	private final EtfDetailService etfDetailService;

	public EtfDetailController(EtfDetailService etfDetailService) {
		this.etfDetailService = etfDetailService;
	}

	// @formatter:off (오류 응답 명세가 한 줄 120자를 넘는다)
	@Operation(operationId = "getEtfDetail", summary = "ETF 상세 조회",
		description = "공개 데이터만 준다(MVP-D01·D02·D07). 상장폐지 ETF는 기본 정보와 마지막 종가만 준다")
	@ApiResponse(responseCode = "200", description = "조회 성공")
	@ApiResponse(responseCode = "404", description = "ETF_NOT_FOUND(없는 종목코드)",
		content = @Content(mediaType = MEDIA_TYPE, schema = @Schema(implementation = ProblemResponse.class)))
	// @formatter:on
	@GetMapping("/api/v1/etfs/{ticker}")
	public EtfDetailResponse get(
		@PathVariable
		String ticker) {
		return etfDetailService.get(ticker);
	}
}
