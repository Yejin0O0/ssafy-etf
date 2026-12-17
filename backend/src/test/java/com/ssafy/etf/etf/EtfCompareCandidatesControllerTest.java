package com.ssafy.etf.etf;

import static org.mockito.BDDMockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import java.math.BigDecimal;
import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import com.ssafy.etf.global.exception.BusinessException;
import com.ssafy.etf.support.ApiSliceTest;

/**
 * 비교 후보 ETF 조회 API의 응답 모양과 오류 응답 (CMP-03, Issue #326).
 */
@ApiSliceTest(EtfCompareCandidatesController.class)
class EtfCompareCandidatesControllerTest {

	private static final String PATH = "/api/v1/etfs/{ticker}/compare-candidates";

	@Autowired
	private MockMvc mockMvc;
	@MockitoBean
	private EtfCompareCandidatesService service;

	@Test
	@DisplayName("비회원도 조회할 수 있고 같은 지수 ETF와 주요 종목 겹침 ETF를 이유 문구에 쓸 값과 함께 받는다")
	void guestCanGetCompareCandidates() throws Exception {
		given(service.get("069500")).willReturn(new EtfCompareCandidatesResponse(
			List.of(new SameIndexCandidate("102110", "TIGER 200", "코스피 200", new BigDecimal("0.0005"),
				7200000000000L, new BigDecimal("1"))),
			List.of(new HoldingOverlapCandidate("229200", "KODEX 코스닥150", 6, List.of("삼성전자", "SK하이닉스"),
				null, null))));

		mockMvc.perform(get(PATH, "069500"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.sameIndex[0].ticker").value("102110"))
			.andExpect(jsonPath("$.sameIndex[0].name").value("TIGER 200"))
			.andExpect(jsonPath("$.sameIndex[0].indexName").value("코스피 200"))
			.andExpect(jsonPath("$.sameIndex[0].totalFee").value(0.0005))
			.andExpect(jsonPath("$.sameIndex[0].netAssets").value(7200000000000L))
			.andExpect(jsonPath("$.sameIndex[0].yieldMultiple").value(1))
			.andExpect(jsonPath("$.holdingOverlap[0].ticker").value("229200"))
			.andExpect(jsonPath("$.holdingOverlap[0].overlapCount").value(6))
			.andExpect(jsonPath("$.holdingOverlap[0].overlapNames[1]").value("SK하이닉스"))
			.andExpect(jsonPath("$.holdingOverlap[0].totalFee").value(org.hamcrest.Matchers.nullValue()))
			.andExpect(jsonPath("$.holdingOverlap[0].netAssets").value(org.hamcrest.Matchers.nullValue()));
	}

	@Test
	@DisplayName("후보가 없으면 두 목록 모두 빈 배열이다")
	void emptyListsAreArrays() throws Exception {
		given(service.get("000000")).willReturn(new EtfCompareCandidatesResponse(List.of(), List.of()));

		mockMvc.perform(get(PATH, "000000"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.sameIndex").isEmpty())
			.andExpect(jsonPath("$.holdingOverlap").isEmpty());
	}

	@Test
	@DisplayName("없는 종목코드면 상세 API와 같은 404 ETF_NOT_FOUND 오류 응답이다")
	void unknownTickerIs404() throws Exception {
		given(service.get("999999")).willThrow(new BusinessException(EtfErrorCode.ETF_NOT_FOUND, "ETF가 없습니다."));

		mockMvc.perform(get(PATH, "999999"))
			.andExpect(status().isNotFound())
			.andExpect(content().contentTypeCompatibleWith("application/problem+json"))
			.andExpect(jsonPath("$.code").value("ETF_NOT_FOUND"));
	}
}
