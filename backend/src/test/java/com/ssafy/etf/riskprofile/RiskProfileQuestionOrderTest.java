package com.ssafy.etf.riskprofile;

import static org.assertj.core.api.Assertions.*;

import java.util.List;
import java.util.Random;
import java.util.stream.IntStream;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.ssafy.etf.riskprofile.RiskProfileQuestions.Option;
import com.ssafy.etf.riskprofile.RiskProfileQuestions.Question;

/**
 * 문항 표시 순서 (MVP-T02, risk-profile-content.md 2절). 시드를 고정한 Random 하나로 여러 번 섞어 본다.
 */
class RiskProfileQuestionOrderTest {

	private static final List<String> TYPE_QUESTION_IDS = List.of("q01", "q02", "q03", "q04", "q05", "q06", "q07",
		"q08", "q09");

	private final RiskProfileQuestions questions = RiskProfileQuestions.load();
	/** 매번 새 시드로 만든 Random의 첫 값은 치우치므로 하나를 이어 쓴다 */
	private final Random random = new Random(42);

	@Test
	@DisplayName("판정 문항 q01~q09가 앞 9개에 오고, 보조 문항 q10·q11이 마지막에 이 순서로 온다")
	void typeQuestionsFirstAndSupportQuestionsLast() {
		for (int i = 0; i < 50; i++) {
			List<String> ids = questionIds(questions.shuffled(random));

			assertThat(ids.subList(0, 9)).containsExactlyInAnyOrderElementsOf(TYPE_QUESTION_IDS);
			assertThat(ids.subList(9, 11)).containsExactly("q10", "q11");
		}
	}

	@Test
	@DisplayName("판정 문항의 순서가 섞인다")
	void typeQuestionsAreShuffled() {
		assertThat(IntStream.range(0, 50).mapToObj(i -> questionIds(questions.shuffled(random)))
			.anyMatch(ids -> !ids.subList(0, 9).equals(TYPE_QUESTION_IDS))).isTrue();
	}

	@Test
	@DisplayName("판정 문항의 선택지 순서가 섞인다")
	void typeQuestionOptionsAreShuffled() {
		assertThat(IntStream.range(0, 50)
			.mapToObj(i -> optionIds(question(questions.shuffled(random), "q01")))
			.anyMatch(ids -> ids.equals(List.of("q01-2", "q01-1")))).isTrue();
	}

	@Test
	@DisplayName("q03-3 '잘 모르겠다'는 섞어도 항상 q03의 맨 아래다")
	void dontKnowStaysAtBottom() {
		for (int i = 0; i < 50; i++) {
			List<String> ids = optionIds(question(questions.shuffled(random), "q03"));

			assertThat(ids).hasSize(3).last().isEqualTo("q03-3");
		}
		assertThat(IntStream.range(0, 50)
			.mapToObj(i -> optionIds(question(questions.shuffled(random), "q03")))
			.anyMatch(ids -> ids.equals(List.of("q03-2", "q03-1", "q03-3")))).isTrue();
	}

	@Test
	@DisplayName("보조 문항의 선택지는 콘텐츠 문서 순서 그대로다")
	void supportQuestionOptionsKeepDocumentOrder() {
		for (int i = 0; i < 50; i++) {
			RiskProfileQuestions shuffled = questions.shuffled(random);

			assertThat(optionIds(question(shuffled, "q10"))).containsExactly("q10-1", "q10-2", "q10-3");
			assertThat(optionIds(question(shuffled, "q11"))).containsExactly("q11-1", "q11-2", "q11-3", "q11-4");
		}
	}

	@Test
	@DisplayName("섞어도 문항 버전과 원래 문항 순서는 바뀌지 않는다")
	void keepsVersionAndOriginal() {
		RiskProfileQuestions shuffled = questions.shuffled(new Random(1));

		assertThat(shuffled.questionVersion()).isEqualTo(questions.questionVersion());
		assertThat(questionIds(questions)).containsExactly("q01", "q02", "q03", "q04", "q05", "q06", "q07", "q08",
			"q09", "q10", "q11");
	}

	private static List<String> questionIds(RiskProfileQuestions questions) {
		return questions.questions().stream().map(Question::questionId).toList();
	}

	private static Question question(RiskProfileQuestions questions, String questionId) {
		return questions.questions().stream()
			.filter(question -> question.questionId().equals(questionId))
			.findFirst()
			.orElseThrow();
	}

	private static List<String> optionIds(Question question) {
		return question.options().stream().map(Option::optionId).toList();
	}
}
