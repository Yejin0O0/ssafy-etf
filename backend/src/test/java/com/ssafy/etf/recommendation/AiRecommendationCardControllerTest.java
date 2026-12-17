package com.ssafy.etf.recommendation;

import static org.mockito.BDDMockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import com.ssafy.etf.auth.AuthErrorCode;
import com.ssafy.etf.auth.AuthenticatedMember;
import com.ssafy.etf.auth.LoginTokenService;
import com.ssafy.etf.etf.EtfSearchResult;
import com.ssafy.etf.etf.EtfSearchService;
import com.ssafy.etf.etf.SearchConditionKey;
import com.ssafy.etf.etf.SearchKeyword;
import com.ssafy.etf.global.exception.BusinessException;
import com.ssafy.etf.global.exception.CommonErrorCode;
import com.ssafy.etf.member.MemberRole;
import com.ssafy.etf.support.ApiSliceTest;

/**
 * AI 추천 카드 API의 인증 선택·비회원 입력·응답 모양 (MVP-L03·L06, Issue #175).
 */
@ApiSliceTest(AiRecommendationCardController.class)
class AiRecommendationCardControllerTest {

	private static final String PATH = "/api/v1/etf-recommendations";
	private static final String TEST_RESULT_PATH = "/api/v1/etf-recommendations/test-result";
	private static final AiRecommendationCardResponse CARD = new AiRecommendationCardResponse(true, true,
		SimilarityStatus.NO_INTEREST_ETF, List.of(new AiRecommendationCardItem("000001", "테스트ETF",
			new BigDecimal("0.0005"), 4, "STOCK", "DOMESTIC", List.of("구성A"), LocalDate.parse("2026-12-10"),
			Map.of())));

	@Autowired
	private MockMvc mvc;
	@MockitoBean
	private AiRecommendationCardService cardService;
	@MockitoBean
	private EtfSearchService etfSearchService;
	@Autowired
	private LoginTokenService loginTokenService;

	@Test
	@DisplayName("비회원은 탭의 테스트 결과를 쿼리로 보내 카드를 받는다")
	void guestSendsResult() throws Exception {
		given(cardService.forGuest("S-M-I", "3년+", "AI·기술", null)).willReturn(CARD);

		mvc.perform(get(PATH).param("profileType", "S-M-I")
			.param("investmentPeriod", "3년+")
			.param("interestTopic", "AI·기술"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.hasRecommendationFactor").value(true))
			.andExpect(jsonPath("$.hasRiskProfile").value(true))
			.andExpect(jsonPath("$.interestEtfStatus").value("NO_INTEREST_ETF"))
			.andExpect(jsonPath("$.items[0].ticker").value("000001"))
			.andExpect(jsonPath("$.items[0].totalFee").value(0.0005))
			.andExpect(jsonPath("$.items[0].riskLevel").value(4))
			.andExpect(jsonPath("$.items[0].topHoldings[0]").value("구성A"))
			.andExpect(jsonPath("$.items[0].dataBaseDate").value("2026-12-10"))
			.andExpect(jsonPath("$.items[0].missingReasons").isMap());
	}

	@Test
	@DisplayName("결과가 없는 비회원은 값을 보내지 않고, 서버는 null로 받는다")
	void guestWithoutResult() throws Exception {
		given(cardService.forGuest(null, null, null, null))
			.willReturn(new AiRecommendationCardResponse(false, false, SimilarityStatus.NO_INTEREST_ETF, List.of()));

		mvc.perform(get(PATH))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.hasRecommendationFactor").value(false))
			.andExpect(jsonPath("$.items").isEmpty());
	}

	@Test
	@DisplayName("비회원 입력이 허용되지 않은 값이면 400 INVALID_INPUT이다")
	void invalidGuestInput() throws Exception {
		given(cardService.forGuest("", null, null, null))
			.willThrow(new BusinessException(CommonErrorCode.INVALID_INPUT, "허용되지 않은 값"));

		mvc.perform(get(PATH).param("profileType", ""))
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.code").value("INVALID_INPUT"));
	}

	@Test
	@DisplayName("회원은 계정의 결과로 카드를 받고, 쿼리의 비회원 입력은 쓰지 않는다")
	void memberUsesAccount() throws Exception {
		given(loginTokenService.authenticate("valid")).willReturn(new AuthenticatedMember(7L, MemberRole.USER, "f"));
		given(cardService.forMember(7L, null)).willReturn(CARD);

		mvc.perform(get(PATH).header(HttpHeaders.AUTHORIZATION, "Bearer valid").param("profileType", "D-T-G"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.items[0].ticker").value("000001"));
		then(cardService).should(never()).forGuest(any(), any(), any(), any());
	}

	@Test
	@DisplayName("만료 토큰이면 비회원으로 넘기지 않고 401 AUTH_TOKEN_EXPIRED다")
	void expiredToken() throws Exception {
		given(loginTokenService.authenticate("expired"))
			.willThrow(new BusinessException(AuthErrorCode.AUTH_TOKEN_EXPIRED, "만료"));

		mvc.perform(get(PATH).header(HttpHeaders.AUTHORIZATION, "Bearer expired"))
			.andExpect(status().isUnauthorized())
			.andExpect(jsonPath("$.code").value("AUTH_TOKEN_EXPIRED"));
		then(cardService).shouldHaveNoInteractions();
	}

	@Test
	@DisplayName("검색어를 q로 받아 정규화한 뒤 카드 후보를 좁히게 넘긴다")
	void passesSearchKeyword() throws Exception {
		EtfSearchResult search = new EtfSearchResult(List.of(), null);
		given(cardService.hasGuestProfile("S-M-I", "3년+", "AI·기술")).willReturn(true);
		given(etfSearchService.search(new SearchKeyword("kodex200", "Kodex 200"), Set.of(), null)).willReturn(search);
		given(cardService.forGuest("S-M-I", "3년+", "AI·기술", search)).willReturn(CARD);

		mvc.perform(get(PATH).param("profileType", "S-M-I")
			.param("investmentPeriod", "3년+")
			.param("interestTopic", "AI·기술")
			.param("q", " Kodex 200 "))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.items[0].ticker").value("000001"));
	}

	@Test
	@DisplayName("회원도 검색어로 카드 후보를 좁힌다")
	void memberPassesSearchKeyword() throws Exception {
		given(loginTokenService.authenticate("valid")).willReturn(new AuthenticatedMember(7L, MemberRole.USER, "f"));
		EtfSearchResult search = new EtfSearchResult(List.of(), null);
		given(etfSearchService.search(new SearchKeyword("kodex", "KODEX"), Set.of(), null)).willReturn(search);
		given(cardService.forMember(7L, search)).willReturn(CARD);

		mvc.perform(get(PATH).header(HttpHeaders.AUTHORIZATION, "Bearer valid").param("q", "KODEX"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.items[0].ticker").value("000001"));
	}

	@Test
	@DisplayName("일반 목록과 같은 drop·interpretationKey로 자연어 검색 결과를 받아 카드 후보를 좁힌다 (MVP-L10)")
	void passesDropAndInterpretationKey() throws Exception {
		EtfSearchResult search = new EtfSearchResult(List.of(), null);
		given(cardService.hasGuestProfile("S-M-I", "3년+", "AI·기술")).willReturn(true);
		given(etfSearchService.search(any(), eq(Set.of(SearchConditionKey.THEME)), eq("abc123"))).willReturn(search);
		given(cardService.forGuest("S-M-I", "3년+", "AI·기술", search)).willReturn(CARD);

		mvc.perform(get(PATH).param("profileType", "S-M-I")
			.param("investmentPeriod", "3년+")
			.param("interestTopic", "AI·기술")
			.param("q", "배당 많이 주는 반도체")
			.param("drop", "theme")
			.param("interpretationKey", "abc123"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.items[0].ticker").value("000001"));
	}

	@Test
	@DisplayName("자연어 검색의 GMS 호출이 실패하면 502 EXTERNAL_SERVICE_ERROR이고 카드를 고르지 않는다")
	void gmsFailureIsBadGateway() throws Exception {
		given(cardService.hasGuestProfile("S-M-I", "3년+", "AI·기술")).willReturn(true);
		given(etfSearchService.search(any(), any(), any()))
			.willThrow(new BusinessException(CommonErrorCode.EXTERNAL_SERVICE_ERROR, "자연어 검색을 처리하지 못했습니다."));

		mvc.perform(get(PATH).param("profileType", "S-M-I")
			.param("investmentPeriod", "3년+")
			.param("interestTopic", "AI·기술")
			.param("q", "배당 많이 주는 반도체"))
			.andExpect(status().isBadGateway())
			.andExpect(jsonPath("$.code").value("EXTERNAL_SERVICE_ERROR"));
		then(cardService).should(never()).forGuest(any(), any(), any(), any());
	}

	@Test
	@DisplayName("비회원 입력이 허용되지 않은 값이면 검색(GMS)보다 먼저 400 INVALID_INPUT이다")
	void invalidGuestInputBeforeSearch() throws Exception {
		given(cardService.hasGuestProfile("", null, null))
			.willThrow(new BusinessException(CommonErrorCode.INVALID_INPUT, "허용되지 않은 값"));

		mvc.perform(get(PATH).param("profileType", "").param("q", "배당 많이 주는 반도체"))
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.code").value("INVALID_INPUT"));
		then(etfSearchService).shouldHaveNoInteractions();
	}

	@Test
	@DisplayName("테스트 결과가 없는 비회원은 카드 후보를 고르지 않으므로 검색어가 있어도 검색(GMS)을 부르지 않는다")
	void guestWithoutResultDoesNotSearch() throws Exception {
		given(cardService.forGuest(null, null, null, null)).willReturn(CARD);

		mvc.perform(get(PATH).param("q", "배당 많이 주는 반도체")).andExpect(status().isOk());

		then(etfSearchService).shouldHaveNoInteractions();
	}

	@Test
	@DisplayName("검색어가 없으면 검색 처리(GMS)를 부르지 않는다")
	void noKeywordDoesNotSearch() throws Exception {
		given(cardService.forGuest(null, null, null, null)).willReturn(CARD);

		mvc.perform(get(PATH)).andExpect(status().isOk());

		then(etfSearchService).shouldHaveNoInteractions();
	}

	@Test
	@DisplayName("공백뿐인 검색어는 검색어 없음으로 본다")
	void blankSearchKeywordIsNoKeyword() throws Exception {
		given(cardService.forGuest(null, null, null, null))
			.willReturn(new AiRecommendationCardResponse(false, false, SimilarityStatus.NO_INTEREST_ETF, List.of()));

		mvc.perform(get(PATH).param("q", "\u3000 "))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.hasRecommendationFactor").value(false));
	}

	@Test
	@DisplayName("검색어가 50자를 넘으면 400 INVALID_INPUT(q, TOO_LONG)이고 카드를 고르지 않는다")
	void tooLongSearchKeyword() throws Exception {
		mvc.perform(get(PATH).param("q", "가".repeat(51)))
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.code").value("INVALID_INPUT"))
			.andExpect(jsonPath("$.errors[0].field").value("q"))
			.andExpect(jsonPath("$.errors[0].code").value("TOO_LONG"));
		then(cardService).shouldHaveNoInteractions();
	}

	@Test
	@DisplayName("테스트 결과 후보는 보낸 결과 값으로 고르고 items로 준다")
	void testResultCandidates() throws Exception {
		given(cardService.forTestResult("S-M-I", "3년+", "AI·기술"))
			.willReturn(new TestResultEtfCandidatesResponse(CARD.items()));

		mvc.perform(get(TEST_RESULT_PATH).param("profileType", "S-M-I")
			.param("investmentPeriod", "3년+")
			.param("interestTopic", "AI·기술"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.items[0].ticker").value("000001"))
			.andExpect(jsonPath("$.items[0].riskLevel").value(4))
			.andExpect(jsonPath("$.hasRecommendationFactor").doesNotExist());
	}

	@Test
	@DisplayName("테스트 결과 후보는 Bearer 헤더가 있어도 인증 서비스를 호출하지 않고 보낸 값으로 고른다")
	void testResultCandidatesIgnoreAccount() throws Exception {
		given(loginTokenService.authenticate("valid")).willThrow(new IllegalStateException("인증 저장소 장애"));
		given(cardService.forTestResult("D-T-G", "1년 안", "상관없음"))
			.willReturn(new TestResultEtfCandidatesResponse(CARD.items()));

		mvc.perform(get(TEST_RESULT_PATH).header(HttpHeaders.AUTHORIZATION, "Bearer valid")
			.param("profileType", "D-T-G")
			.param("investmentPeriod", "1년 안")
			.param("interestTopic", "상관없음"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.items[0].ticker").value("000001"));
		then(loginTokenService).shouldHaveNoInteractions();
		then(cardService).should(never()).forMember(anyLong(), any());
	}

	@Test
	@DisplayName("테스트 결과 후보의 값이 빠지거나 허용되지 않으면 400 INVALID_INPUT이다")
	void testResultCandidatesInvalidInput() throws Exception {
		mvc.perform(get(TEST_RESULT_PATH).param("profileType", "S-M-I"))
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.code").value("INVALID_INPUT"));

		given(cardService.forTestResult("X-X-X", "3년+", "AI·기술"))
			.willThrow(new BusinessException(CommonErrorCode.INVALID_INPUT, "허용되지 않은 값"));
		mvc.perform(get(TEST_RESULT_PATH).param("profileType", "X-X-X")
			.param("investmentPeriod", "3년+")
			.param("interestTopic", "AI·기술"))
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.code").value("INVALID_INPUT"));
	}

	@Test
	@DisplayName("테스트 결과 후보는 공개라 만료 토큰을 보내도 401이 아니라 보낸 값으로 답한다")
	void testResultCandidatesArePublic() throws Exception {
		given(loginTokenService.authenticate("expired"))
			.willThrow(new BusinessException(AuthErrorCode.AUTH_TOKEN_EXPIRED, "만료"));
		given(cardService.forTestResult("S-M-I", "3년+", "AI·기술"))
			.willReturn(new TestResultEtfCandidatesResponse(CARD.items()));

		mvc.perform(get(TEST_RESULT_PATH).header(HttpHeaders.AUTHORIZATION, "Bearer expired")
			.param("profileType", "S-M-I")
			.param("investmentPeriod", "3년+")
			.param("interestTopic", "AI·기술"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.items[0].ticker").value("000001"));
	}
}
