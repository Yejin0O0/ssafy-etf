package com.ssafy.etf.etf;

import static com.ssafy.etf.global.exception.ProblemResponse.*;

import java.time.LocalDate;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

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
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

@Tag(name = "etf")
@RestController
public class EtfListController {

	/** 검색 드롭다운 후보 수 (MVP-S01) */
	static final String SUGGESTION_SIZE = "5";

	private final EtfListService etfListService;
	private final EtfSearchService etfSearchService;

	public EtfListController(EtfListService etfListService, EtfSearchService etfSearchService) {
		this.etfListService = etfListService;
		this.etfSearchService = etfSearchService;
	}

	// @formatter:off (설명과 오류 응답 명세가 한 줄 120자를 넘는다)
	@Operation(operationId = "listEtfs", summary = "일반 ETF 목록 조회",
		description = "상장 ETF를 q로 좁히고 page/size로 나눈다(ADR 0013). 종목 검색(MVP-S02) 결과가 0개면 자연어 검색으로 "
			+ "좁힌다(MVP-L10, ADR 0036)")
	@ApiResponse(responseCode = "200", description = "조회 성공. 범위를 넘은 page는 빈 items")
	@ApiResponse(responseCode = "400", description = "INVALID_INPUT(page·size 범위, 지원하지 않는 sort, q 50자 초과, "
		+ "없는 drop 조건), MALFORMED_REQUEST",
		content = @Content(mediaType = MEDIA_TYPE, schema = @Schema(implementation = ProblemResponse.class)))
	@ApiResponse(responseCode = "409", description = "ETF_LIST_BASE_DATE_CHANGED(baseDate가 서버 기준일과 다름), "
		+ "ETF_SEARCH_INTERPRETATION_CHANGED(interpretationKey가 서버의 해석과 다름)",
		content = @Content(mediaType = MEDIA_TYPE, schema = @Schema(implementation = ProblemResponse.class)))
	@ApiResponse(responseCode = "502", description = "EXTERNAL_SERVICE_ERROR(자연어 검색의 GMS 호출 실패·시간 초과)",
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
		String keyword,
		@Parameter(description = "자연어 검색의 해석 조건 중 뺄 것(응답 conditions[].key). 쉼표로 여럿")
		@RequestParam(required = false)
		List<@Pattern(regexp = SearchConditionKey.PARAM_PATTERN) String> drop,
		@Parameter(description = "같은 검색어의 이전 응답 searchInterpretation.interpretationKey. 다음 페이지·조건 빼기·"
			+ "정렬 변경 요청에 보낸다. 새 검색은 보내지 않는다")
		@Size(max = 64)
		@RequestParam(required = false)
		String interpretationKey) {
		EtfSearchResult search = SearchKeyword.from(keyword)
			.map(present -> etfSearchService.search(present, dropKeys(drop), interpretationKey))
			.orElse(null);
		return etfListService.list(search, EtfListSort.fromParam(sort), page, size, baseDate);
	}

	// @formatter:off (설명이 한 줄 120자를 넘는다)
	@Operation(operationId = "listEtfSearchSuggestions", summary = "검색 드롭다운 후보 조회",
		description = "종목명·종목코드가 q에 맞는 상장 ETF를 관련도순으로 최대 5개 준다(MVP-S01). 자연어 검색을 하지 않고 GMS를 "
			+ "부르지 않는다(MVP-L10 보충 검색창 예시)")
	@ApiResponse(responseCode = "200", description = "조회 성공. 맞는 ETF가 없으면 빈 items")
	@ApiResponse(responseCode = "400", description = "INVALID_INPUT(q가 없거나 50자 초과)",
		content = @Content(mediaType = MEDIA_TYPE, schema = @Schema(implementation = ProblemResponse.class)))
	// @formatter:on
	@GetMapping("/api/v1/etfs/search-suggestions")
	public EtfListResponse suggest(
		@Parameter(name = SearchKeyword.PARAM, description = "검색어. 일반 목록의 q와 같게 정규화한다")
		@NotBlank
		@RequestParam(name = SearchKeyword.PARAM)
		String keyword) {
		EtfSearchResult search = SearchKeyword.from(keyword)
			.map(etfSearchService::searchByName)
			.orElseGet(() -> new EtfSearchResult(List.of(), null));
		return etfListService.list(search, EtfListSort.RELEVANCE, 0, Integer.parseInt(SUGGESTION_SIZE), null);
	}

	private static Set<SearchConditionKey> dropKeys(List<String> drop) {
		Set<SearchConditionKey> keys = EnumSet.noneOf(SearchConditionKey.class);
		if (drop != null) {
			drop.forEach(param -> SearchConditionKey.fromParam(param).ifPresent(keys::add));
		}
		return keys;
	}
}
