package com.ssafy.etf.riskprofile;

import static org.mockito.ArgumentMatchers.*;
import static org.mockito.BDDMockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import java.time.LocalDateTime;
import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import com.ssafy.etf.auth.AuthErrorCode;
import com.ssafy.etf.auth.AuthenticatedMember;
import com.ssafy.etf.auth.LoginTokenService;
import com.ssafy.etf.global.exception.BusinessException;
import com.ssafy.etf.member.MemberRole;
import com.ssafy.etf.support.ApiSliceTest;

/**
 * 회원 테스트 결과 조회 API의 인증·응답 모양 (MVP-T06, MVP-T12, Issue #109).
 */
@ApiSliceTest(RiskProfileResultController.class)
class RiskProfileMemberResultControllerTest {

	private static final String PATH = "/api/v1/members/me/risk-profile-result";
	private static final RiskProfileScore SCORE = new RiskProfileScore("D-T-I", "1~3년", "2차전지", 3, List.of(
		new RiskProfileScore.Axis("SWING", "D", "D 근거"), new RiskProfileScore.Axis("BASKET", "T", "T 근거"),
		new RiskProfileScore.Axis("PAYOUT", "I", "I 근거")));

	@Autowired
	private MockMvc mvc;
	@MockitoBean
	private RiskProfileResultService riskProfileResultService;
	@Autowired
	private LoginTokenService loginTokenService;

	@Test
	@DisplayName("회원은 토큰의 회원 ID로 조회하고 200으로 유형·추천 조건·축별 근거·문항 버전·완료 시각(KST)·version을 받는다")
	void memberReadsOwnResult() throws Exception {
		given(loginTokenService.authenticate("valid")).willReturn(new AuthenticatedMember(7L, MemberRole.USER, "f"));
		given(riskProfileResultService.getMemberResult(7L)).willReturn(new RiskProfileMemberResult(SCORE, 1, false,
			LocalDateTime.parse("2026-12-10T00:05:00"), 3L));

		mvc.perform(get(PATH).header(HttpHeaders.AUTHORIZATION, "Bearer valid"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.profileType").value("D-T-I"))
			.andExpect(jsonPath("$.investmentPeriod").value("1~3년"))
			.andExpect(jsonPath("$.interestTopic").value("2차전지"))
			.andExpect(jsonPath("$.riskLimit").value(3))
			.andExpect(jsonPath("$.axes[0].axis").value("SWING"))
			.andExpect(jsonPath("$.axes[0].side").value("D"))
			.andExpect(jsonPath("$.axes[0].reason").value("D 근거"))
			.andExpect(jsonPath("$.questionVersion").value(1))
			.andExpect(jsonPath("$.questionVersionChanged").value(false))
			.andExpect(jsonPath("$.completedAt").value("2026-12-10T09:05:00+09:00"))
			.andExpect(jsonPath("$.version").value(3))
			.andExpect(jsonPath("$.resultId").doesNotExist());
		then(riskProfileResultService).should().getMemberResult(7L);
	}

	@Test
	@DisplayName("결과가 없으면 404 RISK_PROFILE_RESULT_NOT_FOUND, 회원이 없으면 404 MEMBER_NOT_FOUND로 구분한다")
	void mapsNotFoundCodes() throws Exception {
		given(loginTokenService.authenticate("valid")).willReturn(new AuthenticatedMember(7L, MemberRole.USER, "f"));
		given(riskProfileResultService.getMemberResult(7L))
			.willThrow(new BusinessException(RiskProfileErrorCode.RISK_PROFILE_RESULT_NOT_FOUND, "없음"));

		mvc.perform(get(PATH).header(HttpHeaders.AUTHORIZATION, "Bearer valid"))
			.andExpect(status().isNotFound())
			.andExpect(jsonPath("$.code").value("RISK_PROFILE_RESULT_NOT_FOUND"));
	}

	@Test
	@DisplayName("토큰 없이 부르면 401 UNAUTHORIZED이고 서비스를 부르지 않는다")
	void requiresToken() throws Exception {
		mvc.perform(get(PATH))
			.andExpect(status().isUnauthorized())
			.andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
		then(riskProfileResultService).shouldHaveNoInteractions();
	}

	@Test
	@DisplayName("만료 토큰이면 401 AUTH_TOKEN_EXPIRED다")
	void expiredToken() throws Exception {
		given(loginTokenService.authenticate("expired"))
			.willThrow(new BusinessException(AuthErrorCode.AUTH_TOKEN_EXPIRED, "만료"));

		mvc.perform(get(PATH).header(HttpHeaders.AUTHORIZATION, "Bearer expired"))
			.andExpect(status().isUnauthorized())
			.andExpect(jsonPath("$.code").value("AUTH_TOKEN_EXPIRED"));
		then(riskProfileResultService).should(never()).getMemberResult(anyLong());
	}
}
