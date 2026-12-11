package com.ssafy.etf.recommendation;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.BDDMockito.*;

import java.time.LocalDateTime;
import java.util.Optional;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.ssafy.etf.riskprofile.RiskProfileMemberResult;
import com.ssafy.etf.riskprofile.RiskProfileQuestions;
import com.ssafy.etf.riskprofile.RiskProfileResultService;

/**
 * 추천이 쓰는 투자 성향 테스트 결과 (MVP-L03, MVP-L03 보충, design/risk-level.md 2절, Issue #151).
 */
class RecommendationRiskProfileServiceTest {

	private static final LocalDateTime COMPLETED_AT = LocalDateTime.parse("2026-12-10T00:00:00");

	private final RiskProfileQuestions questions = RiskProfileQuestions.load();
	private final RiskProfileResultService riskProfileResultService = mock(RiskProfileResultService.class);
	private final RecommendationRiskProfileService service = new RecommendationRiskProfileService(questions,
		riskProfileResultService);

	@Test
	@DisplayName("회원의 최신 테스트 결과를 다섯 값과 위험 한도로 바꾼다")
	void memberLatestResult() {
		given(riskProfileResultService.findMemberResult(1L)).willReturn(Optional.of(memberResult("S-M-I", "1~3년",
			"반도체", questions.questionVersion())));

		assertThat(service.forMember(1L)).contains(
			new RecommendationRiskProfile("S", "M", "I", "1~3년", "반도체", 3));
	}

	@Test
	@DisplayName("이전 문항 버전으로 저장된 회원 결과도 다섯 값과 위험 한도로 바꾼다")
	void memberResultOfOldQuestionVersion() {
		given(riskProfileResultService.findMemberResult(1L)).willReturn(Optional.of(memberResult("D-T-G", "3년+",
			"상관없음", questions.questionVersion() - 1)));

		assertThat(service.forMember(1L)).contains(
			new RecommendationRiskProfile("D", "T", "G", "3년+", "상관없음", 1));
	}

	private RiskProfileMemberResult memberResult(String profileType, String investmentPeriod, String interestTopic,
		int questionVersion) {
		return new RiskProfileMemberResult(questions.restore(profileType, investmentPeriod, interestTopic,
			questionVersion), questionVersion, questionVersion != questions.questionVersion(), COMPLETED_AT, 1L);
	}
}
