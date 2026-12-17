package com.ssafy.etf.etf;

import static org.mockito.BDDMockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import com.ssafy.etf.global.exception.BusinessException;
import com.ssafy.etf.global.exception.CommonErrorCode;
import com.ssafy.etf.global.pagination.PageInfo;
import com.ssafy.etf.support.ApiSliceTest;

/**
 * 일반 목록 조회 API의 파라미터 검증과 응답 (MVP-L01·L02·L08, ADR 0013, Issue #60·#81).
 */
@ApiSliceTest(EtfListController.class)
class EtfListControllerTest {

	private static final String PATH = "/api/v1/etfs";
	private static final LocalDate BASE_DATE = LocalDate.parse("2026-12-07");

	@Autowired
	private MockMvc mockMvc;
	@MockitoBean
	private EtfListService etfListService;
	@MockitoBean
	private EtfSearchService etfSearchService;

	@Test
	@DisplayName("비회원도 조회할 수 있고 items, baseDate, page 객체를 받는다")
	void guestCanList() throws Exception {
		given(etfListService.list(null, EtfListSort.NET_ASSETS_DESC, 0, 20, null))
			.willReturn(new EtfListResponse(List.of(), BASE_DATE, new PageInfo(0, 20, true, 41), null));

		mockMvc.perform(get(PATH))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.items").isArray())
			.andExpect(jsonPath("$.baseDate").value("2026-12-07"))
			.andExpect(jsonPath("$.page.number").value(0))
			.andExpect(jsonPath("$.page.size").value(20))
			.andExpect(jsonPath("$.page.hasNext").value(true))
			.andExpect(jsonPath("$.page.totalCount").value(41));
	}

	@Test
	@DisplayName("size를 주지 않으면 20건, page를 주지 않으면 0페이지, 정렬은 순자산총액순으로 조회한다")
	void usesSizeTwentyByDefault() throws Exception {
		given(etfListService.list(any(), any(), anyInt(), anyInt(), any()))
			.willReturn(new EtfListResponse(List.of(), BASE_DATE, new PageInfo(0, 20, false, 0), null));

		mockMvc.perform(get(PATH)).andExpect(status().isOk());

		then(etfListService).should().list(null, EtfListSort.NET_ASSETS_DESC, 0, 20, null);
	}

	@Test
	@DisplayName("page·size·sort·baseDate를 그대로 넘긴다")
	void passesParameters() throws Exception {
		given(etfListService.list(any(), any(), anyInt(), anyInt(), any()))
			.willReturn(new EtfListResponse(List.of(), BASE_DATE, new PageInfo(2, 100, false, 0), null));

		mockMvc.perform(get(PATH).param("page", "2").param("size", "100").param("sort", "netAssets,desc")
			.param("baseDate", "2026-12-07")).andExpect(status().isOk());

		then(etfListService).should().list(null, EtfListSort.NET_ASSETS_DESC, 2, 100, BASE_DATE);
	}

	@ParameterizedTest
	@CsvSource({"'netAssets,desc', NET_ASSETS_DESC", "'totalFee,asc', TOTAL_FEE_ASC",
		"'changeRate,desc', CHANGE_RATE_DESC", "'tradeValue,desc', TRADE_VALUE_DESC"})
	@DisplayName("네 정렬을 받아 그대로 넘긴다")
	void passesEachSort(String param, EtfListSort sort) throws Exception {
		given(etfListService.list(any(), any(), anyInt(), anyInt(), any()))
			.willReturn(new EtfListResponse(List.of(), BASE_DATE, new PageInfo(0, 20, false, 0), null));

		mockMvc.perform(get(PATH).param("sort", param)).andExpect(status().isOk());

		then(etfListService).should().list(null, sort, 0, 20, null);
	}

	@Test
	@DisplayName("비회원도 검색어로 조회할 수 있고, 검색어는 정규화해 검색 처리 결과를 관련도순과 함께 넘긴다")
	void guestCanSearch() throws Exception {
		EtfSearchResult search = new EtfSearchResult(List.of(), null);
		given(etfSearchService.search(new SearchKeyword("kodex200", "KODEX 200"), Set.of(), null)).willReturn(search);
		given(etfListService.list(any(), any(), anyInt(), anyInt(), any()))
			.willReturn(new EtfListResponse(List.of(), BASE_DATE, new PageInfo(0, 5, false, 0), null));

		mockMvc.perform(get(PATH).param("q", " KODEX 200 ").param("sort", "relevance").param("size", "5"))
			.andExpect(status().isOk());

		then(etfListService).should().list(search, EtfListSort.RELEVANCE, 0, 5, null);
	}

	@Test
	@DisplayName("drop과 interpretationKey를 받아 검색 처리에 넘기고, 응답에 해석을 담는다 (MVP-L10)")
	void passesDropAndInterpretationKey() throws Exception {
		SearchInterpretationResponse interpretation = new SearchInterpretationResponse(SearchIntent.ETF_SEARCH,
			List.of(new SearchCondition(SearchConditionKey.THEME, "반도체")), true, "abc123");
		EtfSearchResult search = new EtfSearchResult(List.of(), interpretation);
		given(etfSearchService.search(any(), eq(Set.of(SearchConditionKey.DISTRIBUTION_RATE,
			SearchConditionKey.REGION)), eq("abc123"))).willReturn(search);
		given(etfListService.list(any(), any(), anyInt(), anyInt(), any()))
			.willReturn(new EtfListResponse(List.of(), BASE_DATE, new PageInfo(0, 20, false, 0), interpretation));

		mockMvc.perform(get(PATH).param("q", "배당 많이 주는 미국 반도체")
			.param("drop", "distributionRate,region")
			.param("interpretationKey", "abc123"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.searchInterpretation.searchIntent").value("ETF_SEARCH"))
			.andExpect(jsonPath("$.searchInterpretation.conditions[0].key").value("theme"))
			.andExpect(jsonPath("$.searchInterpretation.conditions[0].value").value("반도체"))
			.andExpect(jsonPath("$.searchInterpretation.hasRemainingMeaning").value(true))
			.andExpect(jsonPath("$.searchInterpretation.interpretationKey").value("abc123"));
	}

	@Test
	@DisplayName("drop에 없는 조건 이름이 있으면 400 INVALID_INPUT이다")
	void rejectsUnknownDrop() throws Exception {
		expectProblem(mockMvc.perform(get(PATH).param("q", "배당").param("drop", "returns")), 400, "INVALID_INPUT");
		then(etfSearchService).shouldHaveNoInteractions();
	}

	@Test
	@DisplayName("자연어 검색 해석이 바뀌었으면 409 ETF_SEARCH_INTERPRETATION_CHANGED, GMS가 실패하면 502 EXTERNAL_SERVICE_ERROR다")
	void propagatesSearchErrors() throws Exception {
		given(etfSearchService.search(any(), any(), eq("old")))
			.willThrow(new BusinessException(EtfErrorCode.ETF_SEARCH_INTERPRETATION_CHANGED, "검색 결과가 바뀌었습니다."));
		given(etfSearchService.search(any(), any(), isNull()))
			.willThrow(new BusinessException(CommonErrorCode.EXTERNAL_SERVICE_ERROR, "자연어 검색을 처리하지 못했습니다."));

		expectProblem(mockMvc.perform(get(PATH).param("q", "배당 반도체").param("interpretationKey", "old")), 409,
			"ETF_SEARCH_INTERPRETATION_CHANGED");
		expectProblem(mockMvc.perform(get(PATH).param("q", "배당 반도체")), 502, "EXTERNAL_SERVICE_ERROR");
		then(etfListService).shouldHaveNoInteractions();
	}

	@Test
	@DisplayName("검색 드롭다운 후보는 종목 검색만 하고 자연어 검색(GMS)을 하지 않는다 (MVP-S01, MVP-L10 보충)")
	void suggestionsUseNameSearchOnly() throws Exception {
		EtfSearchResult search = new EtfSearchResult(List.of(), null);
		given(etfSearchService.searchByName(new SearchKeyword("반도체", "반도체"))).willReturn(search);
		given(etfListService.list(any(), any(), anyInt(), anyInt(), any()))
			.willReturn(new EtfListResponse(List.of(), BASE_DATE, new PageInfo(0, 5, false, 0), null));

		mockMvc.perform(get(PATH + "/search-suggestions").param("q", "반도체")).andExpect(status().isOk());

		then(etfListService).should().list(search, EtfListSort.RELEVANCE, 0, 5, null);
		then(etfSearchService).should(never()).search(any(), any(), any());
	}

	@Test
	@DisplayName("공백만 있는 검색어는 검색어 없이 넘긴다")
	void blankKeywordIsNoKeyword() throws Exception {
		given(etfListService.list(any(), any(), anyInt(), anyInt(), any()))
			.willReturn(new EtfListResponse(List.of(), BASE_DATE, new PageInfo(0, 20, false, 0), null));

		mockMvc.perform(get(PATH).param("q", " 　 ")).andExpect(status().isOk());

		then(etfListService).should().list(null, EtfListSort.NET_ASSETS_DESC, 0, 20, null);
	}

	@Test
	@DisplayName("앞뒤 공백을 뺀 검색어가 50자면 처리하고 51자면 400 INVALID_INPUT(q, TOO_LONG)이다")
	void rejectsKeywordOverFiftyCodePoints() throws Exception {
		given(etfListService.list(any(), any(), anyInt(), anyInt(), any()))
			.willReturn(new EtfListResponse(List.of(), BASE_DATE, new PageInfo(0, 20, false, 0), null));

		mockMvc.perform(get(PATH).param("q", " " + "가".repeat(50) + " ")).andExpect(status().isOk());
		expectProblem(mockMvc.perform(get(PATH).param("q", "가".repeat(51))), 400, "INVALID_INPUT")
			.andExpect(jsonPath("$.errors[0].field").value("q"))
			.andExpect(jsonPath("$.errors[0].code").value("TOO_LONG"));
	}

	@Test
	@DisplayName("검색어가 있으면 각 항목에 matchType을 담는다")
	void returnsMatchType() throws Exception {
		EtfListItem item = new EtfListItem("069500", "KODEX 200", null, null, null, null, null, null, null, null, null,
			null, false, Map.of(), SearchMatchType.EXACT);
		given(etfListService.list(any(), any(), anyInt(), anyInt(), any()))
			.willReturn(new EtfListResponse(List.of(item), BASE_DATE, new PageInfo(0, 20, false, 1), null));

		mockMvc.perform(get(PATH).param("q", "069500"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.items[0].matchType").value("EXACT"));
	}

	@Test
	@DisplayName("size가 100을 넘으면 400 INVALID_INPUT이다")
	void rejectsSizeOverHundred() throws Exception {
		expectProblem(mockMvc.perform(get(PATH).param("size", "101")), 400, "INVALID_INPUT")
			.andExpect(jsonPath("$.errors[0].field").value("size"));
		then(etfListService).shouldHaveNoInteractions();
	}

	@Test
	@DisplayName("size가 1보다 작거나 page가 음수면 400 INVALID_INPUT이다")
	void rejectsOutOfRangePageAndSize() throws Exception {
		expectProblem(mockMvc.perform(get(PATH).param("size", "0")), 400, "INVALID_INPUT");
		expectProblem(mockMvc.perform(get(PATH).param("page", "-1")), 400, "INVALID_INPUT");
		then(etfListService).shouldHaveNoInteractions();
	}

	@Test
	@DisplayName("지원하지 않는 정렬이면 400 INVALID_INPUT이다")
	void rejectsUnknownSort() throws Exception {
		expectProblem(mockMvc.perform(get(PATH).param("sort", "name,asc")), 400, "INVALID_INPUT")
			.andExpect(jsonPath("$.errors[0].field").value("sort"));
		then(etfListService).shouldHaveNoInteractions();
	}

	@Test
	@DisplayName("기준일이 서버와 다르면 409 ETF_LIST_BASE_DATE_CHANGED이고 items가 없다")
	void baseDateChangedIs409() throws Exception {
		given(etfListService.list(null, EtfListSort.NET_ASSETS_DESC, 1, 20, LocalDate.parse("2026-12-04")))
			.willThrow(new BusinessException(EtfErrorCode.ETF_LIST_BASE_DATE_CHANGED, "기준일이 바뀌었습니다."));

		expectProblem(mockMvc.perform(get(PATH).param("page", "1").param("baseDate", "2026-12-04")), 409,
			"ETF_LIST_BASE_DATE_CHANGED")
			.andExpect(jsonPath("$.items").doesNotExist());
	}

	@Test
	@DisplayName("검색 중 목록도 기준일이 서버와 다르면 검색어를 처리하기 전에 409 ETF_LIST_BASE_DATE_CHANGED다")
	void baseDateCheckedBeforeSearch() throws Exception {
		willThrow(new BusinessException(EtfErrorCode.ETF_LIST_BASE_DATE_CHANGED, "기준일이 바뀌었습니다."))
			.given(etfListService).checkBaseDate(LocalDate.parse("2026-12-04"));

		expectProblem(mockMvc.perform(get(PATH).param("q", "배당 반도체").param("page", "1")
			.param("baseDate", "2026-12-04")), 409, "ETF_LIST_BASE_DATE_CHANGED");
		then(etfSearchService).shouldHaveNoInteractions();
	}

	private static ResultActions expectProblem(ResultActions result, int status, String code) throws Exception {
		return result.andExpect(status().is(status))
			.andExpect(content().contentTypeCompatibleWith("application/problem+json"))
			.andExpect(jsonPath("$.code").value(code));
	}
}
