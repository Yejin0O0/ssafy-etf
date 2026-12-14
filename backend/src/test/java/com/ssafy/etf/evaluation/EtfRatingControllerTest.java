package com.ssafy.etf.evaluation;

import static org.mockito.BDDMockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import com.ssafy.etf.auth.AuthErrorCode;
import com.ssafy.etf.auth.AuthenticatedMember;
import com.ssafy.etf.auth.LoginTokenService;
import com.ssafy.etf.etf.EtfErrorCode;
import com.ssafy.etf.global.exception.BusinessException;
import com.ssafy.etf.member.MemberRole;
import com.ssafy.etf.support.ApiSliceTest;

/**
 * ETF 평가 API의 응답 모양, 인증, 오류 응답 (MVP-D08·D09, Issue #238).
 */
@ApiSliceTest(EtfRatingController.class)
class EtfRatingControllerTest {

	private static final String ACCESS = "access-token";
	private static final String FAMILY_ID = "0f8fad5b-d9cb-469f-a165-70867728950e";
	private static final String PATH = "/api/v1/etfs/{ticker}/rating";

	@Autowired
	private MockMvc mockMvc;
	@Autowired
	private LoginTokenService loginTokenService;
	@MockitoBean
	private EtfRatingService ratingService;

	@Test
	@DisplayName("토큰 없이 조회하면 비회원으로 보고 myRating이 null이다")
	void guestGetHasNullMyRating() throws Exception {
		given(ratingService.get("000000", null)).willReturn(new EtfRatingResponse(6, 4, true, null));

		mockMvc.perform(get(PATH, "000000"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.totalCount").value(6))
			.andExpect(jsonPath("$.likeCount").value(4))
			.andExpect(jsonPath("$.demoIncluded").value(true))
			.andExpect(jsonPath("$.myRating").value(org.hamcrest.Matchers.nullValue()));
	}

	@Test
	@DisplayName("로그인하고 조회하면 내 평가를 함께 받는다")
	void memberGetHasMyRating() throws Exception {
		givenLoggedIn(1L);
		given(ratingService.get("000000", 1L)).willReturn(new EtfRatingResponse(2, 1, false, EtfRating.DISLIKE));

		mockMvc.perform(get(PATH, "000000").header(HttpHeaders.AUTHORIZATION, "Bearer " + ACCESS))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.myRating").value("DISLIKE"));
	}

	@Test
	@DisplayName("만료된 토큰으로 조회하면 비회원으로 넘기지 않고 401 AUTH_TOKEN_EXPIRED다")
	void getWithExpiredTokenIs401() throws Exception {
		given(loginTokenService.authenticate("expired"))
			.willThrow(new BusinessException(AuthErrorCode.AUTH_TOKEN_EXPIRED, "만료"));

		expectProblem(mockMvc.perform(get(PATH, "000000").header(HttpHeaders.AUTHORIZATION, "Bearer expired")), 401,
			"AUTH_TOKEN_EXPIRED");
		then(ratingService).shouldHaveNoInteractions();
	}

	@Test
	@DisplayName("없는 종목코드를 조회하면 404 ETF_NOT_FOUND다")
	void getUnknownTickerIs404() throws Exception {
		given(ratingService.get("999999", null))
			.willThrow(new BusinessException(EtfErrorCode.ETF_NOT_FOUND, "없는 종목코드"));

		expectProblem(mockMvc.perform(get(PATH, "999999")), 404, "ETF_NOT_FOUND");
	}

	@Test
	@DisplayName("비회원이 평가를 보내면 401 UNAUTHORIZED다")
	void putRequiresLogin() throws Exception {
		expectProblem(putJson(null, "000000", "{\"rating\":\"LIKE\",\"holdingConfirmed\":true}"), 401, "UNAUTHORIZED");
		then(ratingService).shouldHaveNoInteractions();
	}

	@Test
	@DisplayName("LIKE를 보유 확인과 함께 보내면 서비스 결과를 그대로 돌려준다")
	void putLike() throws Exception {
		givenLoggedIn(1L);
		given(ratingService.put(1L, "000000", EtfRatingChoice.LIKE))
			.willReturn(new EtfRatingResponse(1, 1, false, EtfRating.LIKE));

		putJson(ACCESS, "000000", "{\"rating\":\"LIKE\",\"holdingConfirmed\":true}")
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.totalCount").value(1))
			.andExpect(jsonPath("$.likeCount").value(1))
			.andExpect(jsonPath("$.demoIncluded").value(false))
			.andExpect(jsonPath("$.myRating").value("LIKE"));
	}

	@Test
	@DisplayName("LIKE·DISLIKE에 보유 확인이 없거나 false면 400 INVALID_INPUT이고 서비스를 부르지 않는다")
	void putWithoutHoldingConfirmedIs400() throws Exception {
		givenLoggedIn(1L);

		for (String body : new String[] {"{\"rating\":\"LIKE\"}", "{\"rating\":\"LIKE\",\"holdingConfirmed\":false}",
			"{\"rating\":\"DISLIKE\",\"holdingConfirmed\":false}", "{\"rating\":\"DISLIKE\"}"}) {
			expectProblem(putJson(ACCESS, "000000", body), 400, "INVALID_INPUT")
				.andExpect(jsonPath("$.errors[0].field").value("holdingConfirmed"))
				.andExpect(jsonPath("$.errors[0].code").value("REQUIRED"));
		}
		then(ratingService).shouldHaveNoInteractions();
	}

	@Test
	@DisplayName("NONE은 보유 확인 없이도 받는다")
	void putNoneNeedsNoHoldingConfirmed() throws Exception {
		givenLoggedIn(1L);
		given(ratingService.put(1L, "000000", EtfRatingChoice.NONE))
			.willReturn(new EtfRatingResponse(0, 0, false, null));

		putJson(ACCESS, "000000", "{\"rating\":\"NONE\"}")
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.myRating").value(org.hamcrest.Matchers.nullValue()));
	}

	@Test
	@DisplayName("rating이 없으면 400 INVALID_INPUT, 정해지지 않은 값이면 400 MALFORMED_REQUEST다")
	void putWithBadRating() throws Exception {
		givenLoggedIn(1L);

		expectProblem(putJson(ACCESS, "000000", "{\"holdingConfirmed\":true}"), 400, "INVALID_INPUT")
			.andExpect(jsonPath("$.errors[0].field").value("rating"))
			.andExpect(jsonPath("$.errors[0].code").value("REQUIRED"));
		expectProblem(putJson(ACCESS, "000000", "{\"rating\":\"like\",\"holdingConfirmed\":true}"), 400,
			"MALFORMED_REQUEST");
		then(ratingService).shouldHaveNoInteractions();
	}

	@Test
	@DisplayName("rating을 숫자로 보내면 순서 값으로 읽지 않고 400 MALFORMED_REQUEST이며 서비스를 부르지 않는다")
	void putRejectsNumericRating() throws Exception {
		givenLoggedIn(1L);

		for (String rating : List.of("0", "1", "2")) {
			expectProblem(putJson(ACCESS, "000000", "{\"rating\":" + rating + ",\"holdingConfirmed\":true}"), 400,
				"MALFORMED_REQUEST");
		}
		then(ratingService).shouldHaveNoInteractions();
	}

	@Test
	@DisplayName("없는 종목코드면 404 ETF_NOT_FOUND, 상장폐지면 409 ETF_DELISTED다")
	void putReportsDomainErrors() throws Exception {
		givenLoggedIn(1L);
		given(ratingService.put(1L, "999999", EtfRatingChoice.LIKE))
			.willThrow(new BusinessException(EtfErrorCode.ETF_NOT_FOUND, "없는 종목코드"));
		given(ratingService.put(1L, "000001", EtfRatingChoice.LIKE))
			.willThrow(new BusinessException(EtfErrorCode.ETF_DELISTED, "상장폐지"));

		expectProblem(putJson(ACCESS, "999999", "{\"rating\":\"LIKE\",\"holdingConfirmed\":true}"), 404,
			"ETF_NOT_FOUND");
		expectProblem(putJson(ACCESS, "000001", "{\"rating\":\"LIKE\",\"holdingConfirmed\":true}"), 409,
			"ETF_DELISTED");
	}

	private ResultActions putJson(String token, String ticker, String body) throws Exception {
		var request = put(PATH, ticker).contentType(MediaType.APPLICATION_JSON).content(body);
		if (token != null) {
			request.header(HttpHeaders.AUTHORIZATION, "Bearer " + token);
		}
		return mockMvc.perform(request);
	}

	private void givenLoggedIn(long memberId) {
		given(loginTokenService.authenticate(ACCESS))
			.willReturn(new AuthenticatedMember(memberId, MemberRole.USER, FAMILY_ID));
	}

	private static ResultActions expectProblem(ResultActions result, int status, String code) throws Exception {
		return result.andExpect(status().is(status))
			.andExpect(content().contentTypeCompatibleWith("application/problem+json"))
			.andExpect(jsonPath("$.code").value(code));
	}
}
