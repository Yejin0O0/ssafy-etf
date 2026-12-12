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

import com.ssafy.etf.auth.LoginTokenService;
import com.ssafy.etf.support.ApiSliceTest;

/**
 * 지표 이벤트 기록 API의 요청 검증·인증·응답 모양 (MVP-T11).
 */
@ApiSliceTest(RiskProfileEventController.class)
class RiskProfileEventControllerTest {

	private static final String PATH = "/api/v1/risk-profiles/events";
	private static final String ATTEMPT_ID = "6f1c2a4e-8b7d-4c3a-9e2f-1a2b3c4d5e6f";
	/** MockMvc 요청의 접속 주소 */
	private static final String LOCAL_IP = "127.0.0.1";

	@Autowired
	private MockMvc mvc;
	@MockitoBean
	private RiskProfileEventService riskProfileEventService;
	@Autowired
	private LoginTokenService loginTokenService;

	@Test
	@DisplayName("토큰 없이 테스트 시작을 보내면 204이고 시도 ID·진입 경로·유입 채널을 넘긴다")
	void recordsTestStart() throws Exception {
		mvc.perform(post(PATH).contentType(MediaType.APPLICATION_JSON).content("""
			{"eventType":"test_start","attemptId":"%s","entryPath":"share","channel":"copy"}""".formatted(ATTEMPT_ID)))
			.andExpect(status().isNoContent());

		then(riskProfileEventService).should().record(RiskProfileEvent.testStart(ATTEMPT_ID, "share", "copy"),
			LOCAL_IP);
	}

	@Test
	@DisplayName("종류마다 쓰지 않는 값은 버리고 남긴다")
	void dropsValuesOfOtherEvents() throws Exception {
		mvc.perform(post(PATH).contentType(MediaType.APPLICATION_JSON).content("""
			{"eventType":"share_click","attemptId":"%s","entryPath":"home","shareChannel":"share",\
			"etfTicker":"000001"}""".formatted(ATTEMPT_ID)))
			.andExpect(status().isNoContent());

		then(riskProfileEventService).should().record(RiskProfileEvent.shareClick("share"), LOCAL_IP);
	}

	@Test
	@DisplayName("결과 도달·공유 화면 조회·ETF 후보 클릭도 204로 남긴다")
	void recordsOtherEvents() throws Exception {
		for (String body : List.of("{\"eventType\":\"result_reached\",\"attemptId\":\"%s\"}".formatted(ATTEMPT_ID),
			"{\"eventType\":\"share_view\"}", "{\"eventType\":\"candidate_click\",\"etfTicker\":\"0091P0\"}")) {
			mvc.perform(post(PATH).contentType(MediaType.APPLICATION_JSON).content(body))
				.andExpect(status().isNoContent());
		}

		then(riskProfileEventService).should().record(RiskProfileEvent.resultReached(ATTEMPT_ID), LOCAL_IP);
		then(riskProfileEventService).should().record(RiskProfileEvent.shareView(null), LOCAL_IP);
		then(riskProfileEventService).should().record(RiskProfileEvent.candidateClick("0091P0"), LOCAL_IP);
	}

	@Test
	@DisplayName("유입 채널이 share·copy가 아니면 길이와 상관없이 없음으로 남겨 공유 화면 조회가 전체 집계에 들어간다")
	void unknownChannelIsNone() throws Exception {
		mvc.perform(post(PATH).contentType(MediaType.APPLICATION_JSON)
			.content("{\"eventType\":\"share_view\",\"channel\":\"kakao\"}"))
			.andExpect(status().isNoContent());
		mvc.perform(post(PATH).contentType(MediaType.APPLICATION_JSON).content("""
			{"eventType":"test_start","attemptId":"%s","entryPath":"share","channel":"x"}""".formatted(ATTEMPT_ID)))
			.andExpect(status().isNoContent());

		mvc.perform(post(PATH).contentType(MediaType.APPLICATION_JSON)
			.content("{\"eventType\":\"share_view\",\"channel\":\"%s\"}".formatted("a".repeat(500))))
			.andExpect(status().isNoContent());

		then(riskProfileEventService).should(times(2)).record(RiskProfileEvent.shareView(null), LOCAL_IP);
		then(riskProfileEventService).should().record(RiskProfileEvent.testStart(ATTEMPT_ID, "share", null), LOCAL_IP);
	}

	@Test
	@DisplayName("토큰이 붙어 와도 확인하지 않으므로, 인증 확인이 실패하는 상황에서도 그대로 남긴다")
	void ignoresToken() throws Exception {
		given(loginTokenService.authenticate(anyString())).willThrow(new IllegalStateException("인증 저장소 오류"));

		mvc.perform(post(PATH).header(HttpHeaders.AUTHORIZATION, "Bearer any")
			.contentType(MediaType.APPLICATION_JSON).content("{\"eventType\":\"share_view\",\"channel\":\"share\"}"))
			.andExpect(status().isNoContent());

		then(loginTokenService).shouldHaveNoInteractions();
		then(riskProfileEventService).should().record(RiskProfileEvent.shareView("share"), LOCAL_IP);
	}

	@Test
	@DisplayName("모르는 종류, 종류별 필수값 빠짐, UUID가 아닌 시도 ID, 정해진 값이 아닌 진입 경로·공유 방식·종목코드는 400 "
		+ "INVALID_INPUT이다")
	void rejectsInvalidFields() throws Exception {
		for (String invalid : List.of("{}", "{\"eventType\":\"page_view\"}",
			"{\"eventType\":\"test_start\",\"entryPath\":\"home\"}",
			"{\"eventType\":\"test_start\",\"attemptId\":\"%s\"}".formatted(ATTEMPT_ID),
			"{\"eventType\":\"result_reached\"}",
			"{\"eventType\":\"share_click\"}",
			"{\"eventType\":\"candidate_click\"}",
			"{\"eventType\":\"result_reached\",\"attemptId\":\"not-a-uuid\"}",
			"{\"eventType\":\"test_start\",\"attemptId\":\"%s\",\"entryPath\":\"kakao\"}".formatted(ATTEMPT_ID),
			"{\"eventType\":\"share_click\",\"shareChannel\":\"kakao\"}",
			"{\"eventType\":\"candidate_click\",\"etfTicker\":\"12345\"}")) {
			mvc.perform(post(PATH).contentType(MediaType.APPLICATION_JSON).content(invalid))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("INVALID_INPUT"));
		}
		then(riskProfileEventService).shouldHaveNoInteractions();
	}
}
