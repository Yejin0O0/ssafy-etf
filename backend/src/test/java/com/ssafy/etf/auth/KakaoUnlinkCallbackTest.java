package com.ssafy.etf.auth;

import static org.mockito.BDDMockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import com.ssafy.etf.global.config.ClockConfig;
import com.ssafy.etf.member.MemberDeletion;
import com.ssafy.etf.member.MemberRole;
import com.ssafy.etf.support.ApiSliceTest;

/**
 * 카카오 연결 끊기 알림을 카카오 형식 그대로 보내 실제 보안 필터와 함께 확인한다 (MVP-A06, 인증 설계 04).
 * 국내 삭제 자체는 MemberWithdrawalFlowTest가 실제 DB로 확인한다. 실제 카카오 수신은 서버 이전 때 확인한다.
 */
@ApiSliceTest(KakaoUnlinkCallbackController.class)
@Import({KakaoUnlinkCallbackService.class, ClockConfig.class})
@EnableConfigurationProperties(KakaoProperties.class)
@TestPropertySource(properties = "auth.kakao.admin-key=test-admin-key")
class KakaoUnlinkCallbackTest {
	private static final String CALLBACK = "/api/v1/auth/kakao/unlink-callback";
	private static final String KAKAO_AUTHORIZATION = "KakaoAK test-admin-key";

	@Autowired
	private MockMvc mvc;
	@Autowired
	private LoginTokenService tokens;
	@MockitoBean
	private MemberDeletion deletion;

	@Test
	@DisplayName("카카오가 POST form으로 보낸 알림은 200이고 그 회원번호의 카카오 계정을 지운다")
	void deletesKakaoMemberOnPostNotice() throws Exception {
		given(deletion.deleteKakaoMember(eq("7400901"), any())).willReturn(true);
		mvc.perform(kakaoNotice(post(CALLBACK)).header(HttpHeaders.AUTHORIZATION, KAKAO_AUTHORIZATION))
			.andExpect(status().isOk());
		then(deletion).should().deleteKakaoMember(eq("7400901"), any());
	}

	@Test
	@DisplayName("카카오가 GET 쿼리로 보낸 알림도 같은 주소에서 처리한다")
	void deletesKakaoMemberOnGetNotice() throws Exception {
		mvc.perform(get(CALLBACK).queryParam("app_id", "1234").queryParam("user_id", "7400901")
			.queryParam("referrer_type", "UNLINK_FROM_APPS").header(HttpHeaders.AUTHORIZATION, KAKAO_AUTHORIZATION))
			.andExpect(status().isOk());
		then(deletion).should().deleteKakaoMember(eq("7400901"), any());
	}

	@Test
	@DisplayName("같은 알림을 두 번 받거나 없는 회원번호여도 200이다")
	void answersOkForRepeatedOrUnknownNotice() throws Exception {
		given(deletion.deleteKakaoMember(anyString(), any())).willReturn(false);
		for (int i = 0; i < 2; i++) {
			mvc.perform(kakaoNotice(post(CALLBACK)).header(HttpHeaders.AUTHORIZATION, KAKAO_AUTHORIZATION))
				.andExpect(status().isOk());
		}
		then(deletion).should(times(2)).deleteKakaoMember(eq("7400901"), any());
	}

	@Test
	@DisplayName("인증 헤더가 없거나 키·형식이 다르면 UNAUTHORIZED이고 아무것도 지우지 않는다")
	void rejectsWrongAuthorizationWithoutDeleting() throws Exception {
		given(tokens.authenticate("access")).willReturn(new AuthenticatedMember(7L, MemberRole.USER, "family"));
		mvc.perform(kakaoNotice(post(CALLBACK))).andExpect(status().isUnauthorized())
			.andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
		for (String wrong : new String[] {"KakaoAK other-key", "test-admin-key", "KakaoAK", "kakaoak test-admin-key",
			"KakaoAK test-admin-key-extra", "Bearer access"}) {
			mvc.perform(kakaoNotice(post(CALLBACK)).header(HttpHeaders.AUTHORIZATION, wrong))
				.andExpect(status().isUnauthorized())
				.andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
		}
		then(deletion).shouldHaveNoInteractions();
	}

	@Test
	@DisplayName("헤더가 맞아도 회원번호가 없으면 아무것도 지우지 않고 200이다")
	void ignoresNoticeWithoutUserId() throws Exception {
		mvc.perform(post(CALLBACK).contentType(MediaType.APPLICATION_FORM_URLENCODED).content("app_id=1234")
			.header(HttpHeaders.AUTHORIZATION, KAKAO_AUTHORIZATION)).andExpect(status().isOk());
		then(deletion).shouldHaveNoInteractions();
	}

	/** 카카오가 POST로 보낼 때처럼 값을 form 본문에 담는다 */
	private static MockHttpServletRequestBuilder kakaoNotice(MockHttpServletRequestBuilder request) {
		return request.contentType(MediaType.APPLICATION_FORM_URLENCODED)
			.content("app_id=1234&user_id=7400901&referrer_type=UNLINK_FROM_APPS");
	}
}
