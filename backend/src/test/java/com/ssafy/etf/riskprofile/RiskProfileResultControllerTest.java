package com.ssafy.etf.riskprofile;

import static org.mockito.ArgumentMatchers.*;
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

import com.ssafy.etf.auth.AuthErrorCode;
import com.ssafy.etf.auth.AuthenticatedMember;
import com.ssafy.etf.auth.LoginTokenService;
import com.ssafy.etf.global.exception.BusinessException;
import com.ssafy.etf.member.MemberRole;
import com.ssafy.etf.support.ApiSliceTest;

/**
 * 투자성향 테스트 제출 API의 요청 검증·인증·응답 모양 (MVP-T04).
 */
@ApiSliceTest(RiskProfileResultController.class)
class RiskProfileResultControllerTest {

	private static final String PATH = "/api/v1/risk-profiles/results";
	private static final String ATTEMPT_ID = "6f1c2a4e-8b7d-4c3a-9e2f-1a2b3c4d5e6f";
	private static final RiskProfileScore SCORE = new RiskProfileScore("S-M-I", "1년 안", "반도체", 4, List.of(
		new RiskProfileScore.Axis("SWING", "S", null), new RiskProfileScore.Axis("BASKET", "M", null),
		new RiskProfileScore.Axis("PAYOUT", "I", null)));

	@Autowired
	private MockMvc mvc;
	@MockitoBean
	private RiskProfileResultService riskProfileResultService;
	@Autowired
	private LoginTokenService loginTokenService;

	@Test
	@DisplayName("비회원은 토큰 없이 제출하고 201로 resultId·유형·추천 보조 정보·위험 한도·축별 판정을 받는다")
	void guestSubmits() throws Exception {
		given(riskProfileResultService.submit(isNull(), any()))
			.willReturn(new RiskProfileSubmitResult("0b6e1f2a-1111-4222-8333-944455556666", 1, SCORE));

		mvc.perform(post(PATH).contentType(MediaType.APPLICATION_JSON).content(body(ATTEMPT_ID, "home", null)))
			.andExpect(status().isCreated())
			.andExpect(jsonPath("$.resultId").value("0b6e1f2a-1111-4222-8333-944455556666"))
			.andExpect(jsonPath("$.profileType").value("S-M-I"))
			.andExpect(jsonPath("$.investmentPeriod").value("1년 안"))
			.andExpect(jsonPath("$.interestTopic").value("반도체"))
			.andExpect(jsonPath("$.riskLimit").value(4))
			.andExpect(jsonPath("$.questionVersion").value(1))
			.andExpect(jsonPath("$.axes[0].axis").value("SWING"))
			.andExpect(jsonPath("$.axes[0].side").value("S"))
			.andExpect(jsonPath("$.axes[0].reason").isEmpty());
		then(riskProfileResultService).should().submit(isNull(),
			argThat(submission -> submission.attemptId().equals(ATTEMPT_ID) && submission.answers().size() == 11
				&& submission.entryPath().equals("home") && submission.channel() == null));
	}

	@Test
	@DisplayName("회원은 토큰의 회원 ID로 제출하고 resultId는 null이다")
	void memberSubmits() throws Exception {
		given(loginTokenService.authenticate("valid")).willReturn(new AuthenticatedMember(7L, MemberRole.USER, "f"));
		given(riskProfileResultService.submit(eq(7L), any())).willReturn(new RiskProfileSubmitResult(null, 1, SCORE));

		mvc.perform(post(PATH).header(HttpHeaders.AUTHORIZATION, "Bearer valid")
			.contentType(MediaType.APPLICATION_JSON).content(body(ATTEMPT_ID, "share", "share")))
			.andExpect(status().isCreated())
			.andExpect(jsonPath("$.resultId").isEmpty());
	}

	@Test
	@DisplayName("만료 토큰이면 비회원으로 넘기지 않고 401 AUTH_TOKEN_EXPIRED다")
	void expiredToken() throws Exception {
		given(loginTokenService.authenticate("expired"))
			.willThrow(new BusinessException(AuthErrorCode.AUTH_TOKEN_EXPIRED, "만료"));

		mvc.perform(post(PATH).header(HttpHeaders.AUTHORIZATION, "Bearer expired")
			.contentType(MediaType.APPLICATION_JSON).content(body(ATTEMPT_ID, "home", null)))
			.andExpect(status().isUnauthorized())
			.andExpect(jsonPath("$.code").value("AUTH_TOKEN_EXPIRED"));
		then(riskProfileResultService).shouldHaveNoInteractions();
	}

	@Test
	@DisplayName("시도 ID가 UUID가 아니거나, 진입 경로·유입 채널이 정해진 값이 아니거나, 답이 50개보다 많으면 400 INVALID_INPUT이다")
	void rejectsInvalidFields() throws Exception {
		for (String invalid : List.of(body("not-a-uuid", "home", null), body(ATTEMPT_ID, "kakao", null),
			body(ATTEMPT_ID, "home", "kakao"),
			body(ATTEMPT_ID, "home", null).replace("[{",
				"[" + "{\"questionId\":\"q01\",\"optionId\":\"q01-1\"},".repeat(40) + "{"),
			"{\"questionVersion\": 1, \"answers\": [], \"entryPath\": \"home\"}")) {
			mvc.perform(post(PATH).contentType(MediaType.APPLICATION_JSON).content(invalid))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("INVALID_INPUT"));
		}
		then(riskProfileResultService).shouldHaveNoInteractions();
	}

	@Test
	@DisplayName("서비스의 거절 코드를 상태와 함께 그대로 준다")
	void mapsServiceErrors() throws Exception {
		given(riskProfileResultService.submit(isNull(), any()))
			.willThrow(new BusinessException(RiskProfileErrorCode.RISK_PROFILE_ATTEMPT_EXPIRED, "만료"));

		mvc.perform(post(PATH).contentType(MediaType.APPLICATION_JSON).content(body(ATTEMPT_ID, "home", null)))
			.andExpect(status().isGone())
			.andExpect(jsonPath("$.code").value("RISK_PROFILE_ATTEMPT_EXPIRED"));
	}

	private static String body(String attemptId, String entryPath, String channel) {
		StringBuilder answers = new StringBuilder();
		for (int i = 1; i <= 11; i++) {
			String questionId = "q%02d".formatted(i);
			answers.append(i > 1 ? "," : "")
				.append("{\"questionId\":\"%s\",\"optionId\":\"%s-1\"}".formatted(questionId,
					questionId));
		}
		return "{\"attemptId\":\"%s\",\"questionVersion\":1,\"answers\":[%s],\"entryPath\":\"%s\"%s}".formatted(
			attemptId, answers, entryPath, channel == null ? "" : ",\"channel\":\"" + channel + "\"");
	}
}
