package com.ssafy.etf.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.BDDMockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import com.ssafy.etf.global.exception.BusinessException;
import com.ssafy.etf.global.exception.CommonErrorCode;
import com.ssafy.etf.support.ApiSliceTest;

@ApiSliceTest(PasswordResetController.class)
class PasswordResetControllerTest {

	private static final String REQUEST = "/api/v1/auth/password-reset-requests";
	private static final String RESET = "/api/v1/auth/password-resets";

	@Autowired
	private MockMvc mockMvc;
	@MockitoBean
	private PasswordResetService passwordResetService;

	@Test
	@DisplayName("가입한 이메일과 가입하지 않은 이메일의 재설정 메일 요청 응답은 로그인 없이 똑같은 202다")
	void requestRespondsSameForAnyEmail() throws Exception {
		MvcResult member = requestReset("user@example.com");
		MvcResult nonMember = requestReset("nobody@example.com");

		assertThat(member.getResponse().getContentAsString())
			.isEqualTo(nonMember.getResponse().getContentAsString());
		then(passwordResetService).should().request("user@example.com");
		then(passwordResetService).should().request("nobody@example.com");
	}

	@Test
	@DisplayName("이메일 형식이 아니면 400 INVALID_INPUT이고 메일을 보내지 않는다")
	void rejectsInvalidEmail() throws Exception {
		mockMvc.perform(post(REQUEST)
			.contentType(MediaType.APPLICATION_JSON)
			.content("{\"email\":\"not-an-email\"}"))
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.code").value("INVALID_INPUT"));

		then(passwordResetService).shouldHaveNoInteractions();
	}

	@Test
	@DisplayName("재설정하면 로그인 없이 204이고 토큰을 주지 않는다")
	void resetsWithoutLogin() throws Exception {
		mockMvc.perform(post(RESET)
			.contentType(MediaType.APPLICATION_JSON)
			.content("{\"token\":\"reset-token\",\"newPassword\":\"newpassword2\"}"))
			.andExpect(status().isNoContent())
			.andExpect(cookie().doesNotExist(RefreshTokenCookie.NAME));

		then(passwordResetService).should().reset("reset-token", "newpassword2");
	}

	@Test
	@DisplayName("만료·사용됨·무효 링크는 이유를 구분하지 않고 410 AUTH_PASSWORD_RESET_EXPIRED다")
	void expiredLinkReturns410() throws Exception {
		willThrow(new BusinessException(AuthErrorCode.AUTH_PASSWORD_RESET_EXPIRED, "무효"))
			.given(passwordResetService).reset(anyString(), anyString());

		mockMvc.perform(post(RESET)
			.contentType(MediaType.APPLICATION_JSON)
			.content("{\"token\":\"used\",\"newPassword\":\"newpassword2\"}"))
			.andExpect(status().isGone())
			.andExpect(jsonPath("$.code").value("AUTH_PASSWORD_RESET_EXPIRED"));
	}

	@Test
	@DisplayName("새 비밀번호가 규칙에 맞지 않으면 400 INVALID_INPUT이다")
	void invalidPasswordReturns400() throws Exception {
		willThrow(new BusinessException(CommonErrorCode.INVALID_INPUT, "규칙"))
			.given(passwordResetService).reset(anyString(), anyString());

		mockMvc.perform(post(RESET)
			.contentType(MediaType.APPLICATION_JSON)
			.content("{\"token\":\"reset-token\",\"newPassword\":\"short\"}"))
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.code").value("INVALID_INPUT"));
	}

	private MvcResult requestReset(String email) throws Exception {
		return mockMvc.perform(post(REQUEST)
			.contentType(MediaType.APPLICATION_JSON)
			.content("{\"email\":\"" + email + "\"}"))
			.andExpect(status().isAccepted())
			.andReturn();
	}
}
