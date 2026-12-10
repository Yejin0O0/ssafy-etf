package com.ssafy.etf.riskprofile;

import static org.assertj.core.api.Assertions.*;

import java.util.HashMap;
import java.util.Map;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import com.ssafy.etf.global.exception.BusinessException;

/**
 * 채점과 위험 한도 (MVP-T04, design/risk-level.md 2절, risk-profile-content.md 1절).
 */
class RiskProfileScoringTest {

	private final RiskProfileQuestions questions = RiskProfileQuestions.load();

	@ParameterizedTest(name = "{0}")
	@CsvSource({
		"S-M-I, 1, 1, 1, 1, 1, 1, 1, 1, 1",
		"S-M-G, 1, 1, 1, 1, 1, 1, 2, 2, 2",
		"S-T-I, 1, 1, 1, 2, 2, 2, 1, 1, 1",
		"S-T-G, 1, 1, 1, 2, 2, 2, 2, 2, 2",
		"D-M-I, 2, 2, 2, 1, 1, 1, 1, 1, 1",
		"D-M-G, 2, 2, 2, 1, 1, 1, 2, 2, 2",
		"D-T-I, 2, 2, 2, 2, 2, 2, 1, 1, 1",
		"D-T-G, 2, 2, 2, 2, 2, 2, 2, 2, 2"})
	@DisplayName("세 축을 흔들림-담는 방식-받는 방식 순으로 이어 8유형 코드가 나온다")
	void eightProfileTypes(String profileType, int q01, int q02, int q03, int q04, int q05, int q06, int q07, int q08,
		int q09) {
		Map<String, String> answers = answers(q01, q02, q03, q04, q05, q06, q07, q08, q09, 1, 1);

		assertThat(questions.score(answers).profileType()).isEqualTo(profileType);
	}

	@ParameterizedTest(name = "q01 {0} · q02 {1} · q03 {2} → {3}")
	@CsvSource({
		"2, 2, 1, S", "2, 2, 3, S", "1, 2, 2, D", "2, 1, 2, D", "1, 1, 2, S", "2, 2, 2, D"})
	@DisplayName("담는·받는 방식은 다수결이고, 흔들림 축은 q03이 S나 '잘 모르겠다'면 S, D면 다수결이다")
	void swingAxisVeto(int q01, int q02, int q03, String swing) {
		Map<String, String> answers = answers(q01, q02, q03, 1, 2, 1, 2, 2, 1, 1, 1);

		assertThat(questions.score(answers).profileType()).isEqualTo(swing + "-M-G");
	}

	@ParameterizedTest(name = "{0} · {1} → 위험 한도 {2}")
	@CsvSource({
		"S, 1, 4", "S, 2, 3", "S, 3, 2", "D, 1, 4", "D, 2, 3", "D, 3, 1"})
	@DisplayName("위험 한도 = max(유형 한도 S 2 · D 1, 기간 한도 1년 안 4 · 1~3년 3 · 3년+ 1)")
	void riskLimit(String swing, int q10, int riskLimit) {
		int swingOption = swing.equals("S") ? 1 : 2;
		Map<String, String> answers = answers(swingOption, swingOption, swingOption, 1, 1, 1, 1, 1, 1, q10, 1);

		assertThat(questions.score(answers).riskLimit()).isEqualTo(riskLimit);
	}

	@Test
	@DisplayName("q10·q11은 유형을 바꾸지 않고 투자 기간·관심 분야가 된다")
	void supportAnswersDoNotChangeType() {
		RiskProfileScore first = questions.score(answers(1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1));
		RiskProfileScore second = questions.score(answers(1, 1, 1, 1, 1, 1, 1, 1, 1, 3, 2));

		assertThat(first.profileType()).isEqualTo(second.profileType()).isEqualTo("S-M-I");
		assertThat(first.investmentPeriod()).isEqualTo("1년 안");
		assertThat(first.interestTopic()).isEqualTo("반도체");
		assertThat(second.investmentPeriod()).isEqualTo("3년+");
		assertThat(second.interestTopic()).isEqualTo("AI·기술");
	}

	@Test
	@DisplayName("축별 판정값이 흔들림-담는 방식-받는 방식 순으로 오고, 콘텐츠에 근거 문장이 없으면 null이다")
	void axisResults() {
		RiskProfileScore score = questions.score(answers(2, 2, 2, 2, 2, 2, 1, 1, 1, 2, 4));

		assertThat(score.axes()).extracting(RiskProfileScore.Axis::axis, RiskProfileScore.Axis::side)
			.containsExactly(tuple("SWING", "D"), tuple("BASKET", "T"), tuple("PAYOUT", "I"));
		assertThat(score.axes()).extracting(RiskProfileScore.Axis::reason).containsOnlyNulls();
	}

	@Test
	@DisplayName("저장한 유형과 답으로 다시 만든 결과는 채점 결과와 같다")
	void restoreMatchesScore() {
		Map<String, String> answers = answers(2, 2, 2, 2, 2, 2, 2, 1, 2, 2, 3);

		assertThat(questions.restore("D-T-G", answers)).isEqualTo(questions.score(answers));
	}

	@Test
	@DisplayName("그사이 보조 문항 선택지가 없어져 다시 만들 수 없으면 RISK_PROFILE_ATTEMPT_EXPIRED다")
	void restoreWithRemovedOption() {
		Map<String, String> answers = answers(1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1);
		answers.put("q10", "q10-9");

		assertThatThrownBy(() -> questions.restore("S-M-I", answers)).isInstanceOf(BusinessException.class)
			.extracting(e -> ((BusinessException)e).getErrorCode())
			.isEqualTo(RiskProfileErrorCode.RISK_PROFILE_ATTEMPT_EXPIRED);
	}

	/** 문항마다 고른 선택지 순번 (q01~q11) */
	static Map<String, String> answers(int... picks) {
		Map<String, String> answers = new HashMap<>();
		for (int i = 0; i < picks.length; i++) {
			String questionId = "q%02d".formatted(i + 1);
			answers.put(questionId, questionId + "-" + picks[i]);
		}
		return answers;
	}
}
