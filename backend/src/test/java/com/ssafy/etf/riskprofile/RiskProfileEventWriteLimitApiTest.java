package com.ssafy.etf.riskprofile;

import static org.mockito.ArgumentMatchers.*;
import static org.mockito.BDDMockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.TestPropertySource;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import com.ssafy.etf.support.ApiSliceTest;

/**
 * 쓰기 한도에 걸린 지표 이벤트 요청도 화면 흐름을 막지 않는다 (MVP-T11 보충, Issue #166).
 */
@ApiSliceTest(RiskProfileEventController.class)
@TestPropertySource(properties = "etf.risk-profile.event.write-limit-per-minute=60")
@Import({RiskProfileEventService.class, RiskProfileEventWriteLimiter.class,
	RiskProfileEventWriteLimitApiTest.Config.class})
class RiskProfileEventWriteLimitApiTest {

	private static final String PATH = "/api/v1/risk-profiles/events";

	@Autowired
	private MockMvc mvc;
	@MockitoBean
	private RiskProfileEventMapper riskProfileEventMapper;

	@Test
	@DisplayName("Nginx를 거쳐 같은 요청자가 1분에 61건을 보내도 모두 204이고 60건만 저장한다")
	void overLimitRequestStillGets204() throws Exception {
		for (int i = 0; i < 61; i++) {
			mvc.perform(post(PATH).with(request -> {
				request.setRemoteAddr("172.18.0.5");
				return request;
			}).header("X-Forwarded-For", "203.0.113.10")
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"eventType\":\"share_click\",\"shareChannel\":\"share\"}"))
				.andExpect(status().isNoContent());
		}

		then(riskProfileEventMapper).should(times(60)).insert(any(), any());
	}

	@TestConfiguration
	static class Config {

		@Bean
		Clock clock() {
			return Clock.fixed(Instant.parse("2026-12-10T00:00:00Z"), ZoneOffset.UTC);
		}
	}
}
