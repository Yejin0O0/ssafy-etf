package com.ssafy.etf.riskprofile;

import static org.assertj.core.api.Assertions.*;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.ssafy.etf.riskprofile.RiskProfileQuestions.Option;
import com.ssafy.etf.riskprofile.RiskProfileQuestions.Question;

/**
 * 테스트 콘텐츠 JSON 리소스가 docs/design/risk-profile-content.md와 같은지 (MVP-T02, ADR 0020).
 */
class RiskProfileQuestionsTest {

	private final RiskProfileQuestions questions = RiskProfileQuestions.load();

	@Test
	@DisplayName("문항 버전은 1이고 문항은 q01~q11 11개다")
	void hasElevenQuestionsWithVersionOne() {
		assertThat(questions.questionVersion()).isEqualTo(1);
		assertThat(questions.questions()).extracting(Question::questionId)
			.containsExactly("q01", "q02", "q03", "q04", "q05", "q06", "q07", "q08", "q09", "q10", "q11");
	}

	@Test
	@DisplayName("선택지 ID는 문항 ID-순번이고, 문항마다 선택지 수가 콘텐츠 문서와 같다")
	void optionIdsFollowQuestionIdAndCount() {
		for (Question question : questions.questions()) {
			for (int i = 0; i < question.options().size(); i++) {
				assertThat(question.options().get(i).optionId()).isEqualTo(question.questionId() + "-" + (i + 1));
			}
		}
		assertThat(questions.questions()).extracting(question -> question.options().size())
			.containsExactly(2, 2, 3, 2, 2, 2, 2, 2, 2, 3, 4);
	}

	@Test
	@DisplayName("문항·선택지 문구가 콘텐츠 문서와 같다")
	void textsMatchContentDocument() {
		Question q03 = questions.questions().get(2);
		assertThat(q03.text()).isEqualTo("넣어둔 100만 원이 한 달 만에 80만 원이 됐어요");
		assertThat(q03.options()).extracting(Option::text)
			.containsExactly("더 떨어질까 봐 일단 빼고 싶다", "원래 오르내리는 거니까 기다린다", "잘 모르겠다");
		Question q11 = questions.questions().get(10);
		assertThat(q11.text()).isEqualTo("요즘 관심 가는 분야는? (하나만 선택)");
		assertThat(q11.options()).extracting(Option::text).containsExactly("반도체", "AI·기술", "2차전지", "상관없음");
	}

	@Test
	@DisplayName("판정 문항 q01~q09는 축이 있고 보조 문항 q10·q11은 축이 없다")
	void typeQuestionsHaveAxis() {
		assertThat(questions.questions().subList(0, 9))
			.allSatisfy(question -> assertThat(question.isTypeQuestion()).isTrue());
		assertThat(questions.questions().subList(9, 11))
			.allSatisfy(question -> assertThat(question.isTypeQuestion()).isFalse());
	}

	@Test
	@DisplayName("맨 아래에 고정하는 선택지는 q03-3 '잘 모르겠다' 하나다")
	void onlyDontKnowIsPinnedLast() {
		assertThat(questions.questions()).flatExtracting(Question::options)
			.filteredOn(Option::pinnedLast)
			.extracting(Option::optionId)
			.containsExactly("q03-3");
	}
}
