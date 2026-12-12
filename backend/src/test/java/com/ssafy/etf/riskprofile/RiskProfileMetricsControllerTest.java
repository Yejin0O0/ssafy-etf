package com.ssafy.etf.riskprofile;

import static org.mockito.BDDMockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import com.ssafy.etf.auth.AuthenticatedMember;
import com.ssafy.etf.auth.LoginTokenService;
import com.ssafy.etf.global.exception.BusinessException;
import com.ssafy.etf.global.exception.CommonErrorCode;
import com.ssafy.etf.member.MemberRole;
import com.ssafy.etf.riskprofile.RiskProfileMetricsResponse.RiskProfileCompletionResponse;
import com.ssafy.etf.riskprofile.RiskProfileMetricsResponse.RiskProfileConversionResponse;
import com.ssafy.etf.riskprofile.RiskProfileMetricsResponse.RiskProfileShareConversionResponse;
import com.ssafy.etf.support.ApiSliceTest;

/**
 * 완료율·공유 전환율 관리 API의 권한·요청 검증·응답 모양 (MVP-T11).
 */
@ApiSliceTest(RiskProfileMetricsController.class)
class RiskProfileMetricsControllerTest {

	private static final String PATH = "/api/v1/admin/risk-profile-metrics";
	private static final LocalDate FROM = LocalDate.of(2026, 12, 1);
	private static final LocalDate TO = LocalDate.of(2026, 12, 10);

	@Autowired
	private MockMvc mvc;
	@MockitoBean
	private RiskProfileMetricsService riskProfileMetricsService;
	@Autowired
	private LoginTokenService loginTokenService;

	@Test
	@DisplayName("ADMIN은 기간의 완료율과 전체·share·copy 공유 전환율을 소수 비율로 받고, 분모가 0인 비율은 null이다")
	void adminReadsMetrics() throws Exception {
		given(loginTokenService.authenticate("admin")).willReturn(new AuthenticatedMember(1L, MemberRole.ADMIN, "f"));
		given(riskProfileMetricsService.calculate(FROM, TO)).willReturn(new RiskProfileMetricsResponse(FROM, TO,
			new RiskProfileCompletionResponse(4, 3, new BigDecimal("0.7500")),
			new RiskProfileShareConversionResponse(new RiskProfileConversionResponse(8, 3, new BigDecimal("0.3750")),
				new RiskProfileConversionResponse(2, 1, new BigDecimal("0.5000")),
				new RiskProfileConversionResponse(0, 0, null))));

		mvc.perform(get(PATH).param("from", "2026-12-01").param("to", "2026-12-10")
			.header(HttpHeaders.AUTHORIZATION, "Bearer admin"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.from").value("2026-12-01"))
			.andExpect(jsonPath("$.to").value("2026-12-10"))
			.andExpect(jsonPath("$.completion.startCount").value(4))
			.andExpect(jsonPath("$.completion.reachedCount").value(3))
			.andExpect(jsonPath("$.completion.rate").value(0.75))
			.andExpect(jsonPath("$.shareConversion.all.viewCount").value(8))
			.andExpect(jsonPath("$.shareConversion.all.startCount").value(3))
			.andExpect(jsonPath("$.shareConversion.all.rate").value(0.375))
			.andExpect(jsonPath("$.shareConversion.share.rate").value(0.5))
			.andExpect(jsonPath("$.shareConversion.copy.rate").isEmpty());
	}

	@Test
	@DisplayName("USER는 403 FORBIDDEN, 토큰이 없으면 401 UNAUTHORIZED다")
	void onlyAdmin() throws Exception {
		given(loginTokenService.authenticate("user")).willReturn(new AuthenticatedMember(7L, MemberRole.USER, "f"));

		mvc.perform(get(PATH).param("from", "2026-12-01").param("to", "2026-12-10")
			.header(HttpHeaders.AUTHORIZATION, "Bearer user"))
			.andExpect(status().isForbidden())
			.andExpect(jsonPath("$.code").value("FORBIDDEN"));
		mvc.perform(get(PATH).param("from", "2026-12-01").param("to", "2026-12-10"))
			.andExpect(status().isUnauthorized())
			.andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
		then(riskProfileMetricsService).shouldHaveNoInteractions();
	}

	@Test
	@DisplayName("기간이 빠지면 400 INVALID_INPUT, 날짜 형식이 아니면 400 MALFORMED_REQUEST다")
	void rejectsInvalidPeriod() throws Exception {
		given(loginTokenService.authenticate("admin")).willReturn(new AuthenticatedMember(1L, MemberRole.ADMIN, "f"));

		for (List<String> params : List.of(List.of("from", "2026-12-01"), List.of("to", "2026-12-10"))) {
			var request = get(PATH).header(HttpHeaders.AUTHORIZATION, "Bearer admin");
			for (int i = 0; i < params.size(); i += 2) {
				request.param(params.get(i), params.get(i + 1));
			}
			mvc.perform(request)
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("INVALID_INPUT"));
		}
		mvc.perform(get(PATH).param("from", "2026/12/01").param("to", "2026-12-10")
			.header(HttpHeaders.AUTHORIZATION, "Bearer admin"))
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.code").value("MALFORMED_REQUEST"));
		then(riskProfileMetricsService).shouldHaveNoInteractions();
	}

	@Test
	@DisplayName("서비스가 거절한 기간(시작일이 종료일보다 늦음)은 400 INVALID_INPUT이다")
	void mapsReversedPeriod() throws Exception {
		given(loginTokenService.authenticate("admin")).willReturn(new AuthenticatedMember(1L, MemberRole.ADMIN, "f"));
		given(riskProfileMetricsService.calculate(TO, FROM))
			.willThrow(new BusinessException(CommonErrorCode.INVALID_INPUT, "기간"));

		mvc.perform(get(PATH).param("from", "2026-12-10").param("to", "2026-12-01")
			.header(HttpHeaders.AUTHORIZATION, "Bearer admin"))
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.code").value("INVALID_INPUT"));
	}
}
