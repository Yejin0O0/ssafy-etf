package com.ssafy.etf.auth;

import static org.mockito.ArgumentMatchers.*;
import static org.mockito.BDDMockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import java.util.Map;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import com.ssafy.etf.global.exception.BusinessException;
import com.ssafy.etf.global.exception.CommonErrorCode;
import com.ssafy.etf.support.ApiSliceTest;

@ApiSliceTest(EmailVerificationController.class)
class EmailVerificationControllerTest {

	private static final String SEND = "/api/v1/auth/email-verifications";
	private static final String CONFIRM = "/api/v1/auth/email-verifications/confirm";

	@Autowired
	private MockMvc mockMvc;
	@MockitoBean
	private EmailVerificationService emailVerificationService;

	@Test
	@DisplayName("로그인 없이 인증 코드를 보내고, 코드 유효 시간과 다시 보내기 간격을 준다")
	void sendsCodeWithoutLogin() throws Exception {
		mockMvc.perform(post(SEND)
			.contentType(MediaType.APPLICATION_JSON)
			.content("{\"email\":\"user@example.com\"}"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.expiresInSeconds").value(600))
			.andExpect(jsonPath("$.resendAfterSeconds").value(60));

		then(emailVerificationService).should().send("user@example.com");
	}

	@Test
	@DisplayName("이메일 형식이 아니거나 너무 길면 400 INVALID_INPUT이고 메일을 보내지 않는다")
	void rejectsInvalidEmail() throws Exception {
		mockMvc.perform(post(SEND)
			.contentType(MediaType.APPLICATION_JSON)
			.content("{\"email\":\"not-an-email\"}"))
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.code").value("INVALID_INPUT"))
			.andExpect(jsonPath("$.errors[0].field").value("email"));
		mockMvc.perform(post(SEND)
			.contentType(MediaType.APPLICATION_JSON)
			.content("{\"email\":\"" + "a".repeat(310) + "@example.com\"}"))
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.code").value("INVALID_INPUT"));

		then(emailVerificationService).shouldHaveNoInteractions();
	}

	@Test
	@DisplayName("1분 안에 다시 보내면 429 TOO_MANY_REQUESTS와 남은 초를 본문과 Retry-After로 준다")
	void resendTooSoonReturns429WithRetryAfter() throws Exception {
		willThrow(new BusinessException(CommonErrorCode.TOO_MANY_REQUESTS, "1분 뒤",
			Map.of(BusinessException.RETRY_AFTER_SECONDS, 42L)))
			.given(emailVerificationService).send(anyString());

		mockMvc.perform(post(SEND)
			.contentType(MediaType.APPLICATION_JSON)
			.content("{\"email\":\"user@example.com\"}"))
			.andExpect(status().isTooManyRequests())
			.andExpect(content().contentTypeCompatibleWith("application/problem+json"))
			.andExpect(jsonPath("$.code").value("TOO_MANY_REQUESTS"))
			.andExpect(jsonPath("$.retryAfterSeconds").value(42))
			.andExpect(header().string(HttpHeaders.RETRY_AFTER, "42"));
	}

	@Test
	@DisplayName("코드가 맞으면 로그인 없이 인증 증표를 준다")
	void confirmReturnsVerificationProof() throws Exception {
		given(emailVerificationService.confirm("user@example.com", "123456")).willReturn("proof");

		mockMvc.perform(post(CONFIRM)
			.contentType(MediaType.APPLICATION_JSON)
			.content("{\"email\":\"user@example.com\",\"code\":\"123456\"}"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.verificationProof").value("proof"));
	}

	@Test
	@DisplayName("코드가 틀리면 400 AUTH_VERIFICATION_CODE_MISMATCH와 남은 횟수를 준다")
	void confirmMismatchReturnsRemainingAttempts() throws Exception {
		given(emailVerificationService.confirm(anyString(), anyString()))
			.willThrow(new BusinessException(AuthErrorCode.AUTH_VERIFICATION_CODE_MISMATCH, "틀림",
				Map.of(EmailVerificationService.REMAINING_ATTEMPTS, 3)));

		mockMvc.perform(post(CONFIRM)
			.contentType(MediaType.APPLICATION_JSON)
			.content("{\"email\":\"user@example.com\",\"code\":\"000000\"}"))
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.code").value("AUTH_VERIFICATION_CODE_MISMATCH"))
			.andExpect(jsonPath("$.remainingAttempts").value(3));
	}

	@Test
	@DisplayName("코드가 6자리 숫자가 아니면 400 INVALID_INPUT이고 틀린 횟수로 세지 않는다")
	void rejectsMalformedCode() throws Exception {
		mockMvc.perform(post(CONFIRM)
			.contentType(MediaType.APPLICATION_JSON)
			.content("{\"email\":\"user@example.com\",\"code\":\"12a456\"}"))
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.code").value("INVALID_INPUT"))
			.andExpect(jsonPath("$.errors[0].field").value("code"));

		then(emailVerificationService).shouldHaveNoInteractions();
	}
}
