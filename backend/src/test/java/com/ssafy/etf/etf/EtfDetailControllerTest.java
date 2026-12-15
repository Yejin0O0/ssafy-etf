package com.ssafy.etf.etf;

import static org.mockito.BDDMockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import com.ssafy.etf.global.exception.BusinessException;
import com.ssafy.etf.support.ApiSliceTest;

/**
 * ETF 상세 조회 API의 응답 모양과 오류 응답 (MVP-D01·D07, Issue #228).
 */
@ApiSliceTest(EtfDetailController.class)
class EtfDetailControllerTest {

	private static final String PATH = "/api/v1/etfs/{ticker}";
	private static final LocalDate BASE_DATE = LocalDate.parse("2026-12-10");

	@Autowired
	private MockMvc mockMvc;
	@MockitoBean
	private EtfDetailService etfDetailService;

	@Test
	@DisplayName("비회원도 조회할 수 있고 기본 정보와 영역별 기준일·출처·지연, missingReasons를 받는다")
	void guestCanGetDetail() throws Exception {
		given(etfDetailService.get("000000")).willReturn(new EtfDetailResponse("000000", "테스트ETF", "테스트운용",
			"테스트지수", "STOCK", "DOMESTIC", List.of(), null, LocalDate.parse("2020-01-02"), "LISTED", null,
			new EtfDetailPrice(10000L, new BigDecimal("0.0123"), 500L, false, BASE_DATE, EtfDataSource.KRX, false),
			new EtfDetailReturns(null, null, new BigDecimal("0.12"), null, BASE_DATE, EtfDataSource.ETFRO, true),
			new EtfDetailHoldings(List.of(), null, EtfDataSource.ETFRO, false, false),
			new EtfDetailDistributions("MONTHLY", null,
				List.of(new EtfDistributionPayment(LocalDate.parse("2026-11-28"),
					null, new BigDecimal("12.5"))),
				BASE_DATE, EtfDataSource.ETFRO, false),
			new EtfDetailRisk(4, "STANDARD", 156, null, null, BASE_DATE, new BigDecimal("2")),
			new EtfDetailFees(new BigDecimal("0.0045"), null, null, BASE_DATE, EtfDataSource.ETFRO, false),
			Map.of()));

		mockMvc.perform(get(PATH, "000000"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.ticker").value("000000"))
			.andExpect(jsonPath("$.currencyHedged").value(nullValue()))
			.andExpect(jsonPath("$.delistedOn").value(nullValue()))
			.andExpect(jsonPath("$.themes").isArray())
			.andExpect(jsonPath("$.price.baseDate").value("2026-12-10"))
			.andExpect(jsonPath("$.price.source").value("KRX"))
			.andExpect(jsonPath("$.price.delayed").value(false))
			.andExpect(jsonPath("$.returns.oneMonth").value(nullValue()))
			.andExpect(jsonPath("$.returns.oneYear").value(0.12))
			.andExpect(jsonPath("$.returns.source").value("ETFRO"))
			.andExpect(jsonPath("$.returns.delayed").value(true))
			.andExpect(jsonPath("$.distributions.frequency").value("MONTHLY"))
			.andExpect(jsonPath("$.distributions.payments[0].recordDate").value("2026-11-28"))
			.andExpect(jsonPath("$.distributions.payments[0].payDate").value(nullValue()))
			.andExpect(jsonPath("$.distributions.payments[0].amountPerShare").value(12.5))
			.andExpect(jsonPath("$.distributions.baseDate").value("2026-12-10"))
			.andExpect(jsonPath("$.distributions.source").value("ETFRO"))
			.andExpect(jsonPath("$.distributions.delayed").value(false))
			.andExpect(jsonPath("$.risk.riskLevel").value(4))
			.andExpect(jsonPath("$.risk.method").value("STANDARD"))
			.andExpect(jsonPath("$.risk.weeksUsed").value(156))
			.andExpect(jsonPath("$.risk.calcBaseDate").value("2026-12-10"))
			.andExpect(jsonPath("$.risk.yieldMultiple").value(2))
			.andExpect(jsonPath("$.fees.totalFee").value(0.0045))
			.andExpect(jsonPath("$.fees.ter").value(nullValue()))
			.andExpect(jsonPath("$.fees.source").value("ETFRO"))
			.andExpect(jsonPath("$.missingReasons").isMap());
	}

	@Test
	@DisplayName("없는 종목코드면 404 ETF_NOT_FOUND 오류 응답이다")
	void unknownTickerIs404() throws Exception {
		given(etfDetailService.get("999999"))
			.willThrow(new BusinessException(EtfErrorCode.ETF_NOT_FOUND, "ETF가 없습니다."));

		mockMvc.perform(get(PATH, "999999"))
			.andExpect(status().isNotFound())
			.andExpect(content().contentTypeCompatibleWith("application/problem+json"))
			.andExpect(jsonPath("$.code").value("ETF_NOT_FOUND"));
	}

	private static org.hamcrest.Matcher<Object> nullValue() {
		return org.hamcrest.Matchers.nullValue();
	}
}
