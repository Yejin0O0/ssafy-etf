package com.ssafy.etf.etf;

import static org.mockito.BDDMockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import java.time.LocalDate;
import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import com.ssafy.etf.support.ApiSliceTest;

/**
 * 홈 캐러셀 API 응답 (MVP-H02, ADR 0034).
 */
@ApiSliceTest(HomeEtfIndexController.class)
class HomeEtfIndexControllerTest {

	@Autowired
	private MockMvc mockMvc;
	@MockitoBean
	private HomeEtfIndexService homeEtfIndexService;

	@Test
	@DisplayName("비회원도 조회할 수 있고 baseDate와 6장의 items를 받는다. 대표가 없는 자리는 null이다")
	void guestGetsTodaysSet() throws Exception {
		given(homeEtfIndexService.today()).willReturn(new HomeEtfIndexResponse(LocalDate.parse("2026-12-08"), List.of(
			HomeEtfIndexItem.of(HomeIndex.COVERED_CALL, candidate("441680", "TIGER 미국나스닥100커버드콜", "STOCK", "US")),
			HomeEtfIndexItem.empty(HomeIndex.REITS),
			HomeEtfIndexItem.of(HomeIndex.DOMESTIC_MARKET, candidate("069500", "KODEX 200", "STOCK", "DOMESTIC")),
			HomeEtfIndexItem.empty(HomeIndex.US_MARKET),
			HomeEtfIndexItem.empty(HomeIndex.SEMICONDUCTOR),
			HomeEtfIndexItem.empty(HomeIndex.AI_TECH))));

		mockMvc.perform(get("/api/v1/home/etf-index"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.baseDate").value("2026-12-08"))
			.andExpect(jsonPath("$.items.length()").value(6))
			.andExpect(jsonPath("$.items[0].homeIndex").value("COVERED_CALL"))
			.andExpect(jsonPath("$.items[0].ticker").value("441680"))
			.andExpect(jsonPath("$.items[0].name").value("TIGER 미국나스닥100커버드콜"))
			.andExpect(jsonPath("$.items[0].assetClass").value("STOCK"))
			.andExpect(jsonPath("$.items[0].region").value("US"))
			.andExpect(jsonPath("$.items[0].missingReasons").isMap())
			.andExpect(jsonPath("$.items[0].missingReasons").isEmpty())
			.andExpect(jsonPath("$.items[1].homeIndex").value("REITS"))
			.andExpect(jsonPath("$.items[1].ticker").isEmpty())
			.andExpect(jsonPath("$.items[1].name").isEmpty());
	}

	private static HomeEtfIndexCandidate candidate(String ticker, String name, String assetClass, String region) {
		HomeEtfIndexCandidate candidate = new HomeEtfIndexCandidate();
		candidate.setTicker(ticker);
		candidate.setName(name);
		candidate.setAssetClass(assetClass);
		candidate.setRegion(region);
		return candidate;
	}
}
