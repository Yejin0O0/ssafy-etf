package com.ssafy.etf.riskprofile;

import static org.hamcrest.Matchers.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import org.springframework.test.web.servlet.MockMvc;

import com.ssafy.etf.support.ApiSliceTest;

/**
 * 투자성향 테스트 문항 조회 API (MVP-T02). 실제 문항 리소스로 응답 모양을 확인한다.
 */
@ApiSliceTest(RiskProfileQuestionController.class)
@Import({RiskProfileQuestionService.class, RiskProfileConfig.class})
class RiskProfileQuestionControllerTest {

	@Autowired
	private MockMvc mockMvc;

	@Test
	@DisplayName("비회원도 로그인 없이 문항 버전과 11문항을 받는다")
	void guestGetsQuestions() throws Exception {
		mockMvc.perform(get("/api/v1/risk-profiles/questions"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.questionVersion").value(1))
			.andExpect(jsonPath("$.items.length()").value(11))
			.andExpect(jsonPath("$.items[9].questionId").value("q10"))
			.andExpect(jsonPath("$.items[9].text").value("투자할 돈, 언제쯤 다시 꺼내 쓸 것 같아요?"))
			.andExpect(jsonPath("$.items[9].options[0].optionId").value("q10-1"))
			.andExpect(jsonPath("$.items[9].options[0].text").value("1년 안에 쓸 수도 있다"))
			.andExpect(jsonPath("$.items[10].questionId").value("q11"));
	}

	@Test
	@DisplayName("응답에 축·판정값·점수 같은 채점 정보가 없다")
	void hidesScoring() throws Exception {
		mockMvc.perform(get("/api/v1/risk-profiles/questions"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.items[*]", everyItem(allOf(
				aMapWithSize(3), hasKey("questionId"), hasKey("text"), hasKey("options")))))
			.andExpect(jsonPath("$.items[*].options[*]", everyItem(allOf(
				aMapWithSize(2), hasKey("optionId"), hasKey("text")))));
	}
}
