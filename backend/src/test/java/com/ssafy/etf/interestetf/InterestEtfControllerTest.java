package com.ssafy.etf.interestetf;

import static org.mockito.BDDMockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import com.ssafy.etf.auth.AuthenticatedMember;
import com.ssafy.etf.auth.LoginTokenService;
import com.ssafy.etf.etf.EtfErrorCode;
import com.ssafy.etf.global.exception.BusinessException;
import com.ssafy.etf.member.MemberRole;
import com.ssafy.etf.support.ApiSliceTest;

/**
 * 관심 ETF 추가·해제 API의 응답과 인증 (MVP-W01·W02, Issue #40).
 */
@ApiSliceTest(InterestEtfController.class)
class InterestEtfControllerTest {

	private static final String ACCESS = "access-token";
	private static final String FAMILY_ID = "0f8fad5b-d9cb-469f-a165-70867728950e";
	private static final String PATH = "/api/v1/members/me/interest-etfs/{ticker}";
	private static final String LIST_PATH = "/api/v1/members/me/interest-etfs";

	@Autowired
	private MockMvc mockMvc;
	@Autowired
	private LoginTokenService loginTokenService;
	@MockitoBean
	private InterestEtfService interestEtfService;

	@Test
	@DisplayName("관심 ETF 목록은 items와 공개 종가 기준일을 반환한다")
	void listsInterestEtfs() throws Exception {
		givenLoggedIn(1L);
		given(interestEtfService.list(1L))
			.willReturn(new InterestEtfListResponse(List.of(), LocalDate.parse("2026-12-07")));

		mockMvc.perform(get(LIST_PATH).header(HttpHeaders.AUTHORIZATION, "Bearer " + ACCESS))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.items").isArray())
			.andExpect(jsonPath("$.items").isEmpty())
			.andExpect(jsonPath("$.baseDate").value("2026-12-07"));
	}

	@Test
	@DisplayName("비회원이 관심 ETF 목록을 조회하면 401 UNAUTHORIZED다")
	void listRequiresLogin() throws Exception {
		expectProblem(mockMvc.perform(get(LIST_PATH)), 401, "UNAUTHORIZED");
		then(interestEtfService).shouldHaveNoInteractions();
	}

	@Test
	@DisplayName("추가하면 200과 종목코드, 찜한 시각(KST)을 준다")
	void addsInterestEtf() throws Exception {
		givenLoggedIn(1L);
		given(interestEtfService.add(1L, "005930"))
			.willReturn(new InterestEtf("005930", Instant.parse("2026-12-08T00:00:00Z")));

		mockMvc.perform(put(PATH, "005930").header(HttpHeaders.AUTHORIZATION, "Bearer " + ACCESS))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.ticker").value("005930"))
			.andExpect(jsonPath("$.addedAt").value("2026-12-08T09:00:00+09:00"));
	}

	@Test
	@DisplayName("해제하면 204이고 본문이 없다")
	void removesInterestEtf() throws Exception {
		givenLoggedIn(1L);

		mockMvc.perform(delete(PATH, "005930").header(HttpHeaders.AUTHORIZATION, "Bearer " + ACCESS))
			.andExpect(status().isNoContent())
			.andExpect(content().string(""));
		then(interestEtfService).should().remove(1L, "005930");
	}

	@Test
	@DisplayName("비회원이 추가·해제하면 401 UNAUTHORIZED다")
	void requiresLogin() throws Exception {
		expectProblem(mockMvc.perform(put(PATH, "005930")), 401, "UNAUTHORIZED");
		expectProblem(mockMvc.perform(delete(PATH, "005930")), 401, "UNAUTHORIZED");
		then(interestEtfService).shouldHaveNoInteractions();
	}

	@Test
	@DisplayName("30개를 넘기면 409 INTEREST_ETF_LIMIT_EXCEEDED, 없는 종목코드는 404 ETF_NOT_FOUND다")
	void reportsDomainErrors() throws Exception {
		givenLoggedIn(1L);
		given(interestEtfService.add(1L, "100030"))
			.willThrow(new BusinessException(InterestEtfErrorCode.INTEREST_ETF_LIMIT_EXCEEDED, "30개 초과"));
		given(interestEtfService.add(1L, "999999"))
			.willThrow(new BusinessException(EtfErrorCode.ETF_NOT_FOUND, "없는 종목코드"));

		expectProblem(mockMvc.perform(put(PATH, "100030").header(HttpHeaders.AUTHORIZATION, "Bearer " + ACCESS)),
			409, "INTEREST_ETF_LIMIT_EXCEEDED");
		expectProblem(mockMvc.perform(put(PATH, "999999").header(HttpHeaders.AUTHORIZATION, "Bearer " + ACCESS)),
			404, "ETF_NOT_FOUND");
	}

	private void givenLoggedIn(long memberId) {
		given(loginTokenService.authenticate(ACCESS))
			.willReturn(new AuthenticatedMember(memberId, MemberRole.USER, FAMILY_ID));
	}

	private static void expectProblem(ResultActions result, int status, String code) throws Exception {
		result.andExpect(status().is(status))
			.andExpect(content().contentTypeCompatibleWith("application/problem+json"))
			.andExpect(jsonPath("$.code").value(code));
	}
}
