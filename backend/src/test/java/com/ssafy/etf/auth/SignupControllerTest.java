package com.ssafy.etf.auth;

import static org.hamcrest.Matchers.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.BDDMockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import com.ssafy.etf.global.exception.BusinessException;
import com.ssafy.etf.member.MemberErrorCode;
import com.ssafy.etf.support.ApiSliceTest;

@ApiSliceTest(SignupController.class)
class SignupControllerTest {

	private static final String SIGNUP = "/api/v1/auth/signup";
	private static final String AGREED = "\"agreedToTerms\":true,\"agreedToPrivacy\":true,\"agreedToAge14\":true";

	@Autowired
	private MockMvc mockMvc;
	@MockitoBean
	private SignupService signupService;

	@Test
	@DisplayName("로그인 없이 가입하고, 201로 Access를 본문에 Refresh를 세션 쿠키로 준다")
	void signsUpAndReturnsLoginTokens() throws Exception {
		given(signupService.signup(new EmailSignup("proof", "password1!", "투자자1")))
			.willReturn(new LoginTokens("access", "refresh"));

		mockMvc.perform(post(SIGNUP)
			.contentType(MediaType.APPLICATION_JSON)
			.content(body("\"proof\"")))
			.andExpect(status().isCreated())
			.andExpect(jsonPath("$.accessToken").value("access"))
			.andExpect(header().string(HttpHeaders.SET_COOKIE, allOf(
				org.hamcrest.Matchers.startsWith("refreshToken=refresh"), containsString("HttpOnly"))));
	}

	@ParameterizedTest
	@ValueSource(strings = {"agreedToTerms", "agreedToPrivacy", "agreedToAge14"})
	@DisplayName("필수 동의 중 하나라도 false이거나 없으면 400 INVALID_INPUT이고 가입하지 않는다")
	void rejectsMissingConsent(String consent) throws Exception {
		String refused = body("\"proof\"").replace("\"" + consent + "\":true", "\"" + consent + "\":false");
		String missing = body("\"proof\"").replace(",\"" + consent + "\":true", "")
			.replace("\"" + consent + "\":true,", "");

		for (String content : new String[] {refused, missing}) {
			mockMvc.perform(post(SIGNUP).contentType(MediaType.APPLICATION_JSON).content(content))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("INVALID_INPUT"))
				.andExpect(jsonPath("$.errors[0].field").value(consent));
		}
		then(signupService).shouldHaveNoInteractions();
	}

	@Test
	@DisplayName("증표 없이 가입하면 서비스가 판단해 410 AUTH_VERIFICATION_PROOF_EXPIRED로 답한다")
	void missingProofReturns410() throws Exception {
		given(signupService.signup(any()))
			.willThrow(new BusinessException(AuthErrorCode.AUTH_VERIFICATION_PROOF_EXPIRED, "무효"));

		mockMvc.perform(post(SIGNUP).contentType(MediaType.APPLICATION_JSON).content(body("null")))
			.andExpect(status().isGone())
			.andExpect(jsonPath("$.code").value("AUTH_VERIFICATION_PROOF_EXPIRED"))
			.andExpect(header().doesNotExist(HttpHeaders.SET_COOKIE));
		then(signupService).should().signup(new EmailSignup(null, "password1!", "투자자1"));
	}

	@Test
	@DisplayName("닉네임이 겹치면 409 MEMBER_NICKNAME_DUPLICATED이고 쿠키를 주지 않는다")
	void duplicatedNicknameReturns409() throws Exception {
		given(signupService.signup(any()))
			.willThrow(new BusinessException(MemberErrorCode.MEMBER_NICKNAME_DUPLICATED, "중복"));

		mockMvc.perform(post(SIGNUP).contentType(MediaType.APPLICATION_JSON).content(body("\"proof\"")))
			.andExpect(status().isConflict())
			.andExpect(jsonPath("$.code").value("MEMBER_NICKNAME_DUPLICATED"))
			.andExpect(header().doesNotExist(HttpHeaders.SET_COOKIE));
	}

	@Test
	@DisplayName("비밀번호나 닉네임이 없으면 400 INVALID_INPUT이고 가입하지 않는다")
	void rejectsMissingPasswordOrNickname() throws Exception {
		mockMvc.perform(post(SIGNUP).contentType(MediaType.APPLICATION_JSON)
			.content("{\"verificationProof\":\"proof\",\"nickname\":\"투자자1\"," + AGREED + "}"))
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.code").value("INVALID_INPUT"));
		mockMvc.perform(post(SIGNUP).contentType(MediaType.APPLICATION_JSON)
			.content("{\"verificationProof\":\"proof\",\"password\":\"password1!\"," + AGREED + "}"))
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.code").value("INVALID_INPUT"));
		then(signupService).shouldHaveNoInteractions();
	}

	private static String body(String proofJson) {
		return "{\"verificationProof\":" + proofJson + ",\"password\":\"password1!\",\"nickname\":\"투자자1\","
			+ AGREED + "}";
	}
}
