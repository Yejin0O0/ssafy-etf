package com.ssafy.etf.etf;

import static org.mockito.BDDMockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import java.time.LocalDate;
import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import com.ssafy.etf.global.exception.BusinessException;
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

	@Test
	@DisplayName("비회원도 조회할 수 있고 items, baseDate, page 객체를 받는다")
	void guestCanList() throws Exception {
		given(etfListService.list(EtfListSort.NET_ASSETS_DESC, 0, 20, null))
			.willReturn(new EtfListResponse(List.of(), BASE_DATE, new PageInfo(0, 20, true, 41)));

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
		given(etfListService.list(any(), anyInt(), anyInt(), any()))
			.willReturn(new EtfListResponse(List.of(), BASE_DATE, new PageInfo(0, 20, false, 0)));

		mockMvc.perform(get(PATH)).andExpect(status().isOk());

		then(etfListService).should().list(EtfListSort.NET_ASSETS_DESC, 0, 20, null);
	}

	@Test
	@DisplayName("page·size·sort·baseDate를 그대로 넘긴다")
	void passesParameters() throws Exception {
		given(etfListService.list(any(), anyInt(), anyInt(), any()))
			.willReturn(new EtfListResponse(List.of(), BASE_DATE, new PageInfo(2, 100, false, 0)));

		mockMvc.perform(get(PATH).param("page", "2").param("size", "100").param("sort", "netAssets,desc")
			.param("baseDate", "2026-12-07")).andExpect(status().isOk());

		then(etfListService).should().list(EtfListSort.NET_ASSETS_DESC, 2, 100, BASE_DATE);
	}

	@ParameterizedTest
	@CsvSource({"'netAssets,desc', NET_ASSETS_DESC", "'totalFee,asc', TOTAL_FEE_ASC",
		"'changeRate,desc', CHANGE_RATE_DESC", "'tradeValue,desc', TRADE_VALUE_DESC"})
	@DisplayName("네 정렬을 받아 그대로 넘긴다")
	void passesEachSort(String param, EtfListSort sort) throws Exception {
		given(etfListService.list(any(), anyInt(), anyInt(), any()))
			.willReturn(new EtfListResponse(List.of(), BASE_DATE, new PageInfo(0, 20, false, 0)));

		mockMvc.perform(get(PATH).param("sort", param)).andExpect(status().isOk());

		then(etfListService).should().list(sort, 0, 20, null);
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
		given(etfListService.list(EtfListSort.NET_ASSETS_DESC, 1, 20, LocalDate.parse("2026-12-04")))
			.willThrow(new BusinessException(EtfErrorCode.ETF_LIST_BASE_DATE_CHANGED, "기준일이 바뀌었습니다."));

		expectProblem(mockMvc.perform(get(PATH).param("page", "1").param("baseDate", "2026-12-04")), 409,
			"ETF_LIST_BASE_DATE_CHANGED")
			.andExpect(jsonPath("$.items").doesNotExist());
	}

	private static ResultActions expectProblem(ResultActions result, int status, String code) throws Exception {
		return result.andExpect(status().is(status))
			.andExpect(content().contentTypeCompatibleWith("application/problem+json"))
			.andExpect(jsonPath("$.code").value(code));
	}
}
