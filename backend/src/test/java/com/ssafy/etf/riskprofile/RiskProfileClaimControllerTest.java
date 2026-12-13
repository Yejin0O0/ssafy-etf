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
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import com.ssafy.etf.auth.AuthenticatedMember;
import com.ssafy.etf.auth.LoginTokenService;
import com.ssafy.etf.global.exception.BusinessException;
import com.ssafy.etf.member.MemberRole;
import com.ssafy.etf.support.ApiSliceTest;

/**
 * 결과 이전 API의 인증·입력 검증·응답 모양 (MVP-T12 보충, Issue #191).
 */
@ApiSliceTest(RiskProfileResultController.class)
class RiskProfileClaimControllerTest {

	private static final String PATH = "/api/v1/members/me/risk-profile-result/claim";
	private static final String RESULT_ID = "6f1c2a4e-8b7d-4c3a-9e2f-1a2b3c4d5e6f";
	private static final RiskProfileScore SCORE = new RiskProfileScore("D-T-I", "1~3년", "2차전지", 3, List.of(
		new RiskProfileScore.Axis("SWING", "D", "D 근거"), new RiskProfileScore.Axis("BASKET", "T", "T 근거"),
		new RiskProfileScore.Axis("PAYOUT", "I", "I 근거")));
	private static final RiskProfileMemberResult RESULT = new RiskProfileMemberResult(SCORE, 1, false,
		LocalDateTime.parse("2026-12-10T00:05:00"), 4L);

	@Autowired
	private MockMvc mvc;
	@MockitoBean
	private RiskProfileResultService riskProfileResultService;
	@Autowired
	private LoginTokenService loginTokenService;

	@Test
	@DisplayName("회원이 resultId와 확인한 버전을 보내면 토큰의 회원으로 이전하고 200으로 이전한 뒤 계정 결과를 받는다")
	void claimReturnsAccountResult() throws Exception {
		authenticate();
		given(riskProfileResultService.claimGuestResult(7L, RESULT_ID, 3L)).willReturn(RESULT);

		mvc.perform(post(PATH).header(HttpHeaders.AUTHORIZATION, "Bearer valid")
			.contentType(MediaType.APPLICATION_JSON)
			.content("{\"resultId\":\"" + RESULT_ID + "\",\"expectedVersion\":3}"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.profileType").value("D-T-I"))
			.andExpect(jsonPath("$.completedAt").value("2026-12-10T09:05:00+09:00"))
			.andExpect(jsonPath("$.version").value(4));
	}

	@Test
	@DisplayName("계정 결과가 없었으면 확인한 버전을 null로 보내거나 빼고, 서비스는 null을 받는다")
	void noAccountResultSendsNullVersion() throws Exception {
		authenticate();
		given(riskProfileResultService.claimGuestResult(7L, RESULT_ID, null)).willReturn(RESULT);

		for (String body : List.of("{\"resultId\":\"" + RESULT_ID + "\",\"expectedVersion\":null}",
			"{\"resultId\":\"" + RESULT_ID + "\"}")) {
			mvc.perform(post(PATH).header(HttpHeaders.AUTHORIZATION, "Bearer valid")
				.contentType(MediaType.APPLICATION_JSON).content(body))
				.andExpect(status().isOk());
		}
		then(riskProfileResultService).should(times(2)).claimGuestResult(7L, RESULT_ID, null);
	}

	@Test
	@DisplayName("본문에 유형·답 같은 결과 값을 넣어도 쓰지 않고 resultId와 버전만 서비스에 넘긴다")
	void ignoresResultValuesInBody() throws Exception {
		authenticate();
		given(riskProfileResultService.claimGuestResult(7L, RESULT_ID, null)).willReturn(RESULT);

		mvc.perform(post(PATH).header(HttpHeaders.AUTHORIZATION, "Bearer valid")
			.contentType(MediaType.APPLICATION_JSON)
			.content("{\"resultId\":\"" + RESULT_ID + "\",\"profileType\":\"S-M-I\",\"answers\":[]}"))
			.andExpect(status().isOk());
		then(riskProfileResultService).should().claimGuestResult(7L, RESULT_ID, null);
	}

	@Test
	@DisplayName("resultId가 없거나 UUID가 아니거나 버전이 1보다 작으면 400 INVALID_INPUT이고 서비스를 부르지 않는다")
	void rejectsInvalidInput() throws Exception {
		authenticate();
		for (String invalid : List.of("{}", "{\"resultId\":\"not-a-uuid\"}",
			"{\"resultId\":\"" + RESULT_ID + "\",\"expectedVersion\":0}")) {
			mvc.perform(post(PATH).header(HttpHeaders.AUTHORIZATION, "Bearer valid")
				.contentType(MediaType.APPLICATION_JSON).content(invalid))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("INVALID_INPUT"));
		}
		then(riskProfileResultService).shouldHaveNoInteractions();
	}

	@Test
	@DisplayName("계정 결과가 바뀌었으면 409 RISK_PROFILE_RESULT_VERSION_CHANGED, 이전할 수 없으면 410 RISK_PROFILE_GUEST_RESULT_UNAVAILABLE이다")
	void mapsClaimErrors() throws Exception {
		authenticate();
		given(riskProfileResultService.claimGuestResult(eq(7L), eq(RESULT_ID), any()))
			.willThrow(new BusinessException(RiskProfileErrorCode.RISK_PROFILE_RESULT_VERSION_CHANGED, "바뀜"))
			.willThrow(new BusinessException(RiskProfileErrorCode.RISK_PROFILE_GUEST_RESULT_UNAVAILABLE, "불가"));
		String body = "{\"resultId\":\"" + RESULT_ID + "\"}";

		mvc.perform(post(PATH).header(HttpHeaders.AUTHORIZATION, "Bearer valid")
			.contentType(MediaType.APPLICATION_JSON).content(body))
			.andExpect(status().isConflict())
			.andExpect(jsonPath("$.code").value("RISK_PROFILE_RESULT_VERSION_CHANGED"));
		mvc.perform(post(PATH).header(HttpHeaders.AUTHORIZATION, "Bearer valid")
			.contentType(MediaType.APPLICATION_JSON).content(body))
			.andExpect(status().isGone())
			.andExpect(jsonPath("$.code").value("RISK_PROFILE_GUEST_RESULT_UNAVAILABLE"));
	}

	@Test
	@DisplayName("토큰 없이 부르면 401 UNAUTHORIZED이고 서비스를 부르지 않는다")
	void requiresToken() throws Exception {
		mvc.perform(post(PATH).contentType(MediaType.APPLICATION_JSON).content("{\"resultId\":\"" + RESULT_ID + "\"}"))
			.andExpect(status().isUnauthorized())
			.andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
		then(riskProfileResultService).shouldHaveNoInteractions();
	}

	private void authenticate() {
		given(loginTokenService.authenticate("valid")).willReturn(new AuthenticatedMember(7L, MemberRole.USER, "f"));
	}
}
