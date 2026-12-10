package com.ssafy.etf.etf;

import static com.ssafy.etf.global.exception.ProblemResponse.*;

import java.time.LocalDate;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.ssafy.etf.global.exception.ProblemResponse;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Pattern;

@Tag(name = "etf")
@RestController
public class EtfListController {

	private final EtfListService etfListService;

	public EtfListController(EtfListService etfListService) {
		this.etfListService = etfListService;
	}

	// @formatter:off (설명과 오류 응답 명세가 한 줄 120자를 넘는다)
	@Operation(operationId = "listEtfs", summary = "일반 ETF 목록 조회",
		description = "상장 ETF를 q로 좁히고(MVP-S02) page/size로 나눈다(ADR 0013)")
	@ApiResponse(responseCode = "200", description = "조회 성공. 범위를 넘은 page는 빈 items")
	@ApiResponse(responseCode = "400", description = "INVALID_INPUT(page·size 범위, 지원하지 않는 sort, q 50자 초과), "
		+ "MALFORMED_REQUEST",
		content = @Content(mediaType = MEDIA_TYPE, schema = @Schema(implementation = ProblemResponse.class)))
	@ApiResponse(responseCode = "409", description = "ETF_LIST_BASE_DATE_CHANGED(baseDate가 서버 기준일과 다름)",
		content = @Content(mediaType = MEDIA_TYPE, schema = @Schema(implementation = ProblemResponse.class)))
	// @formatter:on
	@GetMapping("/api/v1/etfs")
	public EtfListResponse list(
		@Parameter(description = "0부터 시작")
		@Min(0)
		@RequestParam(defaultValue = "0")
		int page,
		@Parameter(description = "기본 20, 최대 100")
		@Min(1)
		@Max(100)
		@RequestParam(defaultValue = "20")
		int size,
		@Parameter(description = "필드,방향. 순자산총액순(기본)·총보수 낮은 순·등락률 높은 순·거래대금순·"
			+ "관련도순(relevance, 검색어가 없으면 순자산총액순)", schema = @Schema(allowableValues = {
				EtfListSort.NET_ASSETS, EtfListSort.TOTAL_FEE, EtfListSort.CHANGE_RATE, EtfListSort.TRADE_VALUE,
				EtfListSort.RELEVANCE_PARAM}, defaultValue = EtfListSort.DEFAULT_PARAM))
		@Pattern(regexp = EtfListSort.PARAM_PATTERN)
		@RequestParam(defaultValue = EtfListSort.DEFAULT_PARAM)
		String sort,
		@Parameter(description = "첫 페이지 응답의 baseDate. 두 번째 페이지부터 보낸다")
		@DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
		@RequestParam(required = false)
		LocalDate baseDate,
		@Parameter(name = SearchKeyword.PARAM, description = "검색어. 종목명·종목코드를 정규화해 포함 검색한다. "
			+ "앞뒤 공백을 뺀 50자(코드 포인트)까지, 공백만 있으면 검색어 없음")
		@RequestParam(name = SearchKeyword.PARAM, required = false)
		String keyword) {
		return etfListService.list(SearchKeyword.from(keyword).orElse(null), EtfListSort.fromParam(sort), page, size,
			baseDate);
	}
}
