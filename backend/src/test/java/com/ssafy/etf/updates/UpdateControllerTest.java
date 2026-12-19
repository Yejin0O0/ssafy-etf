package com.ssafy.etf.updates;

import static org.mockito.BDDMockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import java.time.LocalDate;
import java.util.List;

import org.hamcrest.Matchers;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import com.ssafy.etf.auth.AuthErrorCode;
import com.ssafy.etf.auth.AuthenticatedMember;
import com.ssafy.etf.auth.LoginTokenService;
import com.ssafy.etf.global.exception.BusinessException;
import com.ssafy.etf.member.MemberRole;
import com.ssafy.etf.support.ApiSliceTest;

/**
 * ETF 소식 API의 인증 선택과 오류 응답 (UPD-01~05, Issue #349).
 */
@ApiSliceTest(UpdateController.class)
class UpdateControllerTest {

	private static final String ACCESS = "access-token";
	private static final String FAMILY_ID = "0f8fad5b-d9cb-469f-a165-70867728950e";
	private static final UpdatesResponse EMPTY = new UpdatesResponse(null,
		new UpdateHeadlineResponse(UpdateHeadlineType.CONCEPT, null, UpdateConceptCard.INDEX), null, List.of());

	@Autowired
	private MockMvc mockMvc;
	@Autowired
	private LoginTokenService loginTokenService;
	@MockitoBean
	private UpdateQueryService queryService;

	@Test
	@DisplayName("토큰 없이 조회하면 비회원으로 보고 내 관심 ETF 소식이 null이다")
	void guestGetsNullInterest() throws Exception {
		given(queryService.getUpdates(null)).willReturn(EMPTY);

		mockMvc.perform(get("/api/v1/updates"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.interest").value(Matchers.nullValue()))
			.andExpect(jsonPath("$.headline.conceptKey").value("INDEX"))
			.andExpect(jsonPath("$.market").isArray());
	}

	@Test
	@DisplayName("로그인하고 조회하면 회원 ID로 조회한다")
	void memberGetsOwnInterest() throws Exception {
		given(loginTokenService.authenticate(ACCESS))
			.willReturn(new AuthenticatedMember(7L, MemberRole.USER, FAMILY_ID));
		given(queryService.getUpdates(7L)).willReturn(new UpdatesResponse(null, EMPTY.headline(),
			new UpdateInterestResponse(false, List.of(), List.of()), List.of()));

		mockMvc.perform(get("/api/v1/updates").header(HttpHeaders.AUTHORIZATION, "Bearer " + ACCESS))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.interest.hasInterestEtfs").value(false));
	}

	@Test
	@DisplayName("만료된 토큰은 비회원으로 넘기지 않고 401 AUTH_TOKEN_EXPIRED, 무효 토큰은 AUTH_TOKEN_INVALID다")
	void badTokensAre401() throws Exception {
		given(loginTokenService.authenticate("expired"))
			.willThrow(new BusinessException(AuthErrorCode.AUTH_TOKEN_EXPIRED, "만료"));
		given(loginTokenService.authenticate("invalid"))
			.willThrow(new BusinessException(AuthErrorCode.AUTH_TOKEN_INVALID, "무효"));

		for (String path : List.of("/api/v1/updates", "/api/v1/updates/1")) {
			expectProblem(mockMvc.perform(get(path).header(HttpHeaders.AUTHORIZATION, "Bearer expired")), 401,
				"AUTH_TOKEN_EXPIRED");
			expectProblem(mockMvc.perform(get(path).header(HttpHeaders.AUTHORIZATION, "Bearer invalid")), 401,
				"AUTH_TOKEN_INVALID");
		}
		then(queryService).shouldHaveNoInteractions();
	}

	@Test
	@DisplayName("상세는 토큰 없이 열리고, 볼 수 없는 소식은 404 UPDATE_NOT_FOUND다")
	void detail() throws Exception {
		given(queryService.getUpdate(1L, null)).willReturn(new UpdateDetailResponse(1L, UpdateSource.BOK,
			UpdateType.BASE_RATE, "가짜 기준금리", LocalDate.of(2097, 1, 10), null, false, "https://example.invalid",
			false, null, false, false, null, null, new UpdateNextActionResponse(
				UpdateNextActionType.BASE_RATE_CONCEPT, null)));
		given(queryService.getUpdate(2L, null))
			.willThrow(new BusinessException(UpdateErrorCode.UPDATE_NOT_FOUND, "없음"));

		mockMvc.perform(get("/api/v1/updates/1"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.publishedAt").value(Matchers.nullValue()))
			.andExpect(jsonPath("$.nextAction.type").value("BASE_RATE_CONCEPT"));
		expectProblem(mockMvc.perform(get("/api/v1/updates/2")), 404, "UPDATE_NOT_FOUND");
	}

	private static ResultActions expectProblem(ResultActions result, int status, String code) throws Exception {
		return result.andExpect(status().is(status))
			.andExpect(content().contentTypeCompatibleWith("application/problem+json"))
			.andExpect(jsonPath("$.code").value(code));
	}
}
