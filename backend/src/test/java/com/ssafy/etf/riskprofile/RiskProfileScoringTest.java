package com.ssafy.etf.riskprofile;

import static org.assertj.core.api.Assertions.*;

import java.util.HashMap;
import java.util.Map;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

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
	@DisplayName("축별 판정값이 흔들림-담는 방식-받는 방식 순으로 오고, 축마다 판정값의 근거 문장이 온다")
	void axisResults() {
		RiskProfileScore score = questions.score(answers(2, 2, 2, 2, 2, 2, 1, 1, 1, 2, 4));

		assertThat(score.axes()).extracting(RiskProfileScore.Axis::axis, RiskProfileScore.Axis::side)
			.containsExactly(tuple("SWING", "D"), tuple("BASKET", "T"), tuple("PAYOUT", "I"));
		assertThat(score.axes()).extracting(RiskProfileScore.Axis::reason)
			.containsExactly(questions.axisReasons().get("D"), questions.axisReasons().get("T"),
				questions.axisReasons().get("I"))
			.doesNotContainNull();
	}

	@Test
	@DisplayName("돈 상황 문항에서 '잘 모르겠다'를 골라 신중(S)이 되어도 S의 근거 문장이 온다")
	void dontKnowGetsCautiousReason() {
		RiskProfileScore score = questions.score(answers(2, 2, 3, 1, 1, 1, 2, 2, 2, 2, 4));

		assertThat(score.axes()).extracting(RiskProfileScore.Axis::side).containsExactly("S", "M", "G");
		assertThat(score.axes()).extracting(RiskProfileScore.Axis::reason)
			.containsExactly(questions.axisReasons().get("S"), questions.axisReasons().get("M"),
				questions.axisReasons().get("G"))
			.doesNotContainNull();
	}

	@Test
	@DisplayName("저장한 첫 채점 값으로 다시 만든 결과는 채점 결과와 같다")
	void replayMatchesScore() {
		RiskProfileScore score = questions.score(answers(2, 2, 2, 2, 2, 2, 2, 1, 2, 2, 3));

		assertThat(questions.replay(score.profileType(), score.investmentPeriod(), score.interestTopic(),
			score.riskLimit())).isEqualTo(score);
	}

	@Test
	@DisplayName("다시 만들 때 지금 선택지로 다시 채점하지 않아, 지금 문항에 없는 값도 그대로 돌려준다")
	void replayKeepsStoredValues() {
		RiskProfileScore replayed = questions.replay("S-M-I", "6개월 안", "바이오", 5);

		assertThat(replayed).extracting(RiskProfileScore::investmentPeriod, RiskProfileScore::interestTopic,
			RiskProfileScore::riskLimit).containsExactly("6개월 안", "바이오", 5);
	}

	@ParameterizedTest(name = "{0} · {1} → 위험 한도 {2}")
	@CsvSource({
		"S-M-I, 1년 안, 4", "S-T-G, 1~3년, 3", "S-M-G, 3년+, 2", "D-M-I, 1년 안, 4", "D-T-I, 1~3년, 3",
		"D-T-G, 3년+, 1"})
	@DisplayName("회원 결과는 저장한 유형·투자 기간으로 위험 한도를 다시 계산한다 (MVP-T06)")
	void restoreRecalculatesRiskLimit(String profileType, String investmentPeriod, int riskLimit) {
		RiskProfileScore restored = questions.restore(profileType, investmentPeriod, "반도체",
			questions.questionVersion());

		assertThat(restored.riskLimit()).isEqualTo(riskLimit);
		assertThat(restored).extracting(RiskProfileScore::profileType, RiskProfileScore::investmentPeriod,
			RiskProfileScore::interestTopic).containsExactly(profileType, investmentPeriod, "반도체");
	}

	@Test
	@DisplayName("저장된 문항 버전이 지금과 같으면 근거 문장을 채우고, 다르면 판정값만 두고 근거 문장은 null이다 (MVP-T06)")
	void restoreHidesReasonsWhenQuestionVersionChanged() {
		RiskProfileQuestions withReasons = new RiskProfileQuestions(2, questions.questions(),
			Map.of("D", "D 근거", "T", "T 근거", "I", "I 근거"));

		RiskProfileScore same = withReasons.restore("D-T-I", "1~3년", "2차전지", 2);
		RiskProfileScore changed = withReasons.restore("D-T-I", "1~3년", "2차전지", 1);

		assertThat(same.axes()).extracting(RiskProfileScore.Axis::reason)
			.containsExactly("D 근거", "T 근거", "I 근거");
		assertThat(changed.axes()).extracting(RiskProfileScore.Axis::side).containsExactly("D", "T", "I");
		assertThat(changed.axes()).extracting(RiskProfileScore.Axis::reason).containsOnlyNulls();
		assertThat(changed.riskLimit()).isEqualTo(same.riskLimit()).isEqualTo(3);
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
