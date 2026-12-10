package com.ssafy.etf.riskprofile;

import static org.assertj.core.api.Assertions.*;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.ssafy.etf.global.exception.BusinessException;
import com.ssafy.etf.global.exception.CommonErrorCode;

/**
 * 제출 답 검증과 문항 버전 확인 (MVP-T04 보충: 문항 버전과 제출 검증).
 */
class RiskProfileAnswerValidationTest {

	private final RiskProfileQuestions questions = RiskProfileQuestions.load();

	@Test
	@DisplayName("11문항에 그 문항의 선택지가 하나씩 오면 문항 ID → 선택지 ID로 돌려준다")
	void validAnswers() {
		Map<String, String> answers = questions.validate(1, allAnswers());

		assertThat(answers).hasSize(11).containsEntry("q03", "q03-3").containsEntry("q11", "q11-4");
	}

	@Test
	@DisplayName("문항 버전이 지금과 다르면 RISK_PROFILE_QUESTION_VERSION_CHANGED다")
	void versionChanged() {
		assertThatThrownBy(() -> questions.validate(2, allAnswers())).isInstanceOf(BusinessException.class)
			.extracting(e -> ((BusinessException)e).getErrorCode())
			.isEqualTo(RiskProfileErrorCode.RISK_PROFILE_QUESTION_VERSION_CHANGED);
	}

	@Test
	@DisplayName("빠진 문항이 있으면 INVALID_INPUT이다")
	void missingQuestion() {
		List<RiskProfileAnswer> answers = allAnswers();
		answers.removeLast();

		assertInvalid(answers);
	}

	@Test
	@DisplayName("같은 문항이 두 번 오면 INVALID_INPUT이다")
	void duplicatedQuestion() {
		List<RiskProfileAnswer> answers = allAnswers();
		answers.set(10, new RiskProfileAnswer("q10", "q10-1"));

		assertInvalid(answers);
	}

	@Test
	@DisplayName("다른 문항의 선택지가 오면 INVALID_INPUT이다")
	void optionOfOtherQuestion() {
		List<RiskProfileAnswer> answers = allAnswers();
		answers.set(0, new RiskProfileAnswer("q01", "q02-1"));

		assertInvalid(answers);
	}

	@Test
	@DisplayName("없는 문항이나 없는 선택지가 오면 INVALID_INPUT이다")
	void unknownQuestionOrOption() {
		List<RiskProfileAnswer> unknownOption = allAnswers();
		unknownOption.set(0, new RiskProfileAnswer("q01", "q01-3"));
		List<RiskProfileAnswer> unknownQuestion = allAnswers();
		unknownQuestion.add(new RiskProfileAnswer("q12", "q12-1"));

		assertInvalid(unknownOption);
		assertInvalid(unknownQuestion);
	}

	private void assertInvalid(List<RiskProfileAnswer> answers) {
		assertThatThrownBy(() -> questions.validate(1, answers)).isInstanceOf(BusinessException.class)
			.extracting(e -> ((BusinessException)e).getErrorCode())
			.isEqualTo(CommonErrorCode.INVALID_INPUT);
	}

	/** q01~q11 모두 마지막 선택지 */
	private static List<RiskProfileAnswer> allAnswers() {
		int[] lastOption = {2, 2, 3, 2, 2, 2, 2, 2, 2, 3, 4};
		List<RiskProfileAnswer> answers = new ArrayList<>();
		for (int i = 0; i < lastOption.length; i++) {
			String questionId = "q%02d".formatted(i + 1);
			answers.add(new RiskProfileAnswer(questionId, questionId + "-" + lastOption[i]));
		}
		return answers;
	}
}
