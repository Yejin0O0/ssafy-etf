package com.ssafy.etf.updates;

import static org.assertj.core.api.Assertions.*;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.ssafy.etf.updates.UpdateExplanationChecker.CheckOutcome;

/**
 * 소식 해설 규칙 검사 1~5 (UPD-06 보충 '검사', Issue #348). 원문과 해설은 가짜 값이다.
 */
class UpdateExplanationCheckerTest {

	static final String SOURCE = String.join("\n",
		"1. 신주의 종류와 수",
		"보통주식 (주) | -",
		"기타주식 (주) | 2,760,691",
		"Acme Corp reported revenue of $15.3 billion for the third quarter.",
		"2. 증자방식: 제3자배정증자",
		"Acme Corp reported revenue of $15.3 B for the third quarter.",
		"The announcement date is 2026-01-02.",
		"발행가액 | 5,000");

	private final UpdateExplanationChecker checker = new UpdateExplanationChecker(
		UpdateExplanationRules.load("v1"));

	@Test
	@DisplayName("모든 검사를 통과한 해설은 그대로 남고 통과한 검사가 기록된다")
	void passesValidExplanation() {
		CheckOutcome outcome = checker.check(json("기타주식 2,760,691주를 새로 발행해요.",
			item("기타주식 2,760,691주를 새로 발행해요.", "기타주식 (주): 2,760,691")), SOURCE);

		assertThat(outcome).isInstanceOf(CheckOutcome.Passed.class);
		CheckOutcome.Passed passed = (CheckOutcome.Passed)outcome;
		assertThat(passed.explanation().items()).hasSize(1);
		assertThat(passed.droppedItemCount()).isZero();
	}

	@Test
	@DisplayName("근거문장은 공백과 표 구분자를 뺀 부분 문자열로 대조한다")
	void matchesEvidenceIgnoringWhitespaceAndTableSeparators() {
		CheckOutcome outcome = checker.check(json("증자 방식이 정해졌어요.",
			item("증자 방식은 제3자배정증자예요.", "증자방식 : 제3자 배정증자")), SOURCE);

		assertThat(outcome).isInstanceOf(CheckOutcome.Passed.class);
	}

	@Test
	@DisplayName("통과한 근거는 LLM이 낸 글이 아니라 원문에서 맞춘 구간으로 저장한다(표 구분자는 '항목: 값' 꼴)")
	void storesEvidenceAsSourceSpan() {
		CheckOutcome.Passed passed = (CheckOutcome.Passed)checker.check(json("기타주식을 발행해요.",
			item("기타주식 2,760,691주를 발행해요.", "기타주식(주):2,760,691"),
			item("증자 방식은 제3자배정증자예요.", "증자방식 : 제3자 배정증자")), SOURCE);

		assertThat(passed.explanation().items()).extracting(UpdateExplanation.Item::evidence)
			.containsExactly("기타주식 (주): 2,760,691", "증자방식: 제3자배정증자");
	}

	@Test
	@DisplayName("근거문장이 원문 발췌에 없는 항목은 버린다")
	void dropsItemWhoseEvidenceIsNotInSourceText() {
		CheckOutcome.Passed passed = (CheckOutcome.Passed)checker.check(json("증자 방식이 정해졌어요.",
			item("증자 방식은 제3자배정증자예요.", "2. 증자방식: 제3자배정증자"),
			item("회사가 공장을 지어요.", "회사는 신규 공장을 건설한다.")), SOURCE);

		assertThat(passed.explanation().items()).extracting(UpdateExplanation.Item::sentence)
			.containsExactly("증자 방식은 제3자배정증자예요.");
		assertThat(passed.droppedItemCount()).isEqualTo(1);
	}

	@Test
	@DisplayName("'...'로 이은 근거문장은 버린다")
	void dropsItemWithEllipsisEvidence() {
		CheckOutcome.Passed passed = (CheckOutcome.Passed)checker.check(json("증자 방식이 정해졌어요.",
			item("증자 방식은 제3자배정증자예요.", "2. 증자방식: 제3자배정증자"),
			item("신주를 발행해요.", "1. 신주의 종류와 수 ... 기타주식")), SOURCE);

		assertThat(passed.droppedItemCount()).isEqualTo(1);
	}

	@Test
	@DisplayName("남은 항목이 없으면 그 시도는 근거 대조 실패다")
	void failsWhenNoItemRemains() {
		assertThat(checker.check(json("공장을 지어요.", item("회사가 공장을 지어요.", "회사는 공장을 건설한다.")), SOURCE))
			.isEqualTo(new CheckOutcome.Failed(UpdateCheck.EVIDENCE));
	}

	@Test
	@DisplayName("항목 문장의 숫자가 근거문장에 같은 표기로 없으면 그 항목을 버린다")
	void dropsItemWithDifferentNumber() {
		CheckOutcome.Passed passed = (CheckOutcome.Passed)checker.check(json("증자 방식이 정해졌어요.",
			item("증자 방식은 제3자배정증자예요.", "2. 증자방식: 제3자배정증자"),
			item("보통주 2,760,691주를 발행해요.", "보통주식 (주): -")), SOURCE);

		assertThat(passed.explanation().items()).hasSize(1);
		assertThat(passed.droppedItemCount()).isEqualTo(1);
	}

	@Test
	@DisplayName("쉼표 바로 뒤에 붙은 숫자도 숫자 대조에서 빠지지 않는다")
	void checksNumberRightAfterComma() {
		assertThat(UpdateExplanationChecker.numbers("보통주,2,760,690주"))
			.containsExactly(new UpdateExplanationChecker.NumberToken("2,760,690", "", ""));
	}

	@Test
	@DisplayName("배수 단위 약어는 숫자와 띄어 써도 같은 단위로 대조한다")
	void readsScaleAbbreviationAfterSpace() {
		String evidence = "Acme Corp reported revenue of $15.3 B for the third quarter.";

		assertThat(checker.check(json("Acme Corp가 매출을 발표했어요.", item("매출은 $15.3이에요.", evidence)), SOURCE))
			.isEqualTo(new CheckOutcome.Failed(UpdateCheck.NUMBER));
		assertThat(checker.check(json("Acme Corp가 매출을 발표했어요.", item("매출은 $15.3B예요.", evidence)), SOURCE))
			.isInstanceOf(CheckOutcome.Passed.class);
	}

	@Test
	@DisplayName("날짜는 숫자로 쪼개지 않고 표기 그대로 대조해, 월·일을 바꾼 날짜는 실패다")
	void comparesDateAsWhole() {
		String evidence = "The announcement date is 2026-01-02.";

		assertThat(checker.check(json("Acme Corp가 발표했어요.", item("발표일은 2026-02-01이에요.", evidence)), SOURCE))
			.isEqualTo(new CheckOutcome.Failed(UpdateCheck.NUMBER));
		assertThat(checker.check(json("Acme Corp가 발표했어요.", item("발표일은 2026-01-02예요.", evidence)), SOURCE))
			.isInstanceOf(CheckOutcome.Passed.class);
	}

	@Test
	@DisplayName("통화·비율 표시가 양쪽에 있으면 같아야 한다. 근거에 표시가 없는 숫자(표 칸)는 표시를 붙여도 된다")
	void comparesCurrencyAndPercentMarks() {
		String evidence = "Acme Corp reported revenue of $15.3 billion for the third quarter.";

		assertThat(checker.check(json("Acme Corp가 매출을 발표했어요.", item("매출은 15.3 billion원이에요.", evidence)),
			SOURCE)).isEqualTo(new CheckOutcome.Failed(UpdateCheck.NUMBER));
		assertThat(checker.check(json("Acme Corp가 매출을 발표했어요.", item("매출은 15.3% 늘었어요.", evidence)),
			SOURCE)).isEqualTo(new CheckOutcome.Failed(UpdateCheck.NUMBER));
		assertThat(checker.check(json("Acme Corp가 매출을 발표했어요.", item("매출은 15.3 billion달러예요.", evidence)),
			SOURCE)).isInstanceOf(CheckOutcome.Passed.class);
		assertThat(checker.check(json("보통주를 발행해요.", item("발행가는 5,000원이에요.", "발행가액 | 5,000")), SOURCE))
			.isInstanceOf(CheckOutcome.Passed.class);
	}

	@Test
	@DisplayName("단위를 바꾼 숫자(billion → 억)는 숫자 대조 실패다")
	void dropsItemWithConvertedUnit() {
		String evidence = "Acme Corp reported revenue of $15.3 billion for the third quarter.";

		assertThat(checker.check(json("Acme Corp가 매출을 발표했어요.", item("매출은 153억 달러예요.", evidence)), SOURCE))
			.isEqualTo(new CheckOutcome.Failed(UpdateCheck.NUMBER));
		assertThat(checker.check(json("Acme Corp가 매출을 발표했어요.", item("매출은 15.3억 달러예요.", evidence)), SOURCE))
			.isEqualTo(new CheckOutcome.Failed(UpdateCheck.NUMBER));
		assertThat(checker.check(json("Acme Corp가 매출을 발표했어요.", item("매출은 $15.3 billion이에요.", evidence)),
			SOURCE)).isInstanceOf(CheckOutcome.Passed.class);
	}

	@Test
	@DisplayName("한줄요약의 숫자는 남은 항목의 근거문장 중 하나에 같은 표기로 있어야 한다")
	void failsWhenSummaryNumberNotInRemainingEvidence() {
		assertThat(checker.check(json("기타주식 2,760,691주를 새로 발행해요.",
			item("증자 방식은 제3자배정증자예요.", "2. 증자방식: 제3자배정증자"),
			item("기타주식 2,760,691주를 발행해요.", "회사는 신규 공장을 건설한다.")), SOURCE))
			.isEqualTo(new CheckOutcome.Failed(UpdateCheck.NUMBER));
	}

	@Test
	@DisplayName("금지 표현이 든 해설은 실패다. 근거문장은 검사하지 않는다")
	void failsOnForbiddenExpression() {
		assertThat(checker.check(json("실적이 좋아질 것으로 기대돼요.", item("증자 방식은 제3자배정증자예요.",
			"2. 증자방식: 제3자배정증자")), SOURCE)).isEqualTo(new CheckOutcome.Failed(UpdateCheck.FORBIDDEN));
		assertThat(checker.check(json("증자 방식이 정해졌어요.", item("증자 방식은 제3자배정증자예요.", "2. 증자방식: 제3자배정증자"))
			.replace("\"terms\":[]", "\"terms\":[{\"term\":\"유상증자\",\"description\":\"주가에 영향을 줘요.\"}]"),
			SOURCE)).isEqualTo(new CheckOutcome.Failed(UpdateCheck.FORBIDDEN));
	}

	@Test
	@DisplayName("'주식매수청구권' 같은 법률 용어는 금지 표현으로 보지 않는다")
	void allowsLegalTermException() {
		assertThat(checker.check(json("주식매수청구권 절차가 있어요.", item("증자 방식은 제3자배정증자예요.",
			"2. 증자방식: 제3자배정증자")), SOURCE)).isInstanceOf(CheckOutcome.Passed.class);
		assertThat(checker.check(json("주식매수청구권과 별도로 매수를 권해요.", item("증자 방식은 제3자배정증자예요.",
			"2. 증자방식: 제3자배정증자")), SOURCE)).isEqualTo(new CheckOutcome.Failed(UpdateCheck.FORBIDDEN));
	}

	@Test
	@DisplayName("영문 문장이 섞인 해설은 실패다")
	void failsOnEnglishSentence() {
		String evidence = "Acme Corp reported revenue of $15.3 billion for the third quarter.";

		assertThat(checker.check(json("Acme Corp가 매출을 발표했어요.",
			item("Acme Corp reported revenue of $15.3 billion.", evidence)), SOURCE))
			.isEqualTo(new CheckOutcome.Failed(UpdateCheck.LANGUAGE));
	}

	@Test
	@DisplayName("회사명·티커·통화 기호·단위 약어만 영문인 해설은 통과한다")
	void allowsCompanyNameTickerAndCurrency() {
		String evidence = "Acme Corp reported revenue of $15.3 billion for the third quarter.";

		assertThat(checker.check(json("Bank of America Corp(ACME)의 실적이 나왔어요.",
			item("Acme Corp의 매출은 $15.3 billion이에요.", evidence)), SOURCE))
			.isInstanceOf(CheckOutcome.Passed.class);
		assertThat(checker.check(json("Jack in the Box Inc.의 실적이 나왔어요.",
			item("Acme Corp의 매출은 $15.3 billion이에요.", evidence)), SOURCE))
			.as("회사명 안의 소문자 연결어(in, the)는 영문 문장으로 세지 않는다").isInstanceOf(CheckOutcome.Passed.class);
		assertThat(checker.check(json("Sales are in the US라고 발표했어요.",
			item("Acme Corp의 매출은 $15.3 billion이에요.", evidence)), SOURCE))
			.as("대문자 낱말 사이가 아닌 연결어는 센다").isEqualTo(new CheckOutcome.Failed(UpdateCheck.LANGUAGE));
		assertThat(checker.check(json("lululemon athletica inc.의 실적이 나왔어요.",
			item("Acme Corp의 매출은 $15.3 billion이에요.", evidence)), SOURCE))
			.as("법인 표시(inc 등)로 끝나는 구간은 소문자 회사명으로 본다").isInstanceOf(CheckOutcome.Passed.class);
		assertThat(checker.check(json("Sales are increasing at lululemon athletica inc.라고 발표했어요.",
			item("Acme Corp의 매출은 $15.3 billion이에요.", evidence)), SOURCE))
			.as("회사명 앞의 영문 문장은 그대로 검사한다").isEqualTo(new CheckOutcome.Failed(UpdateCheck.LANGUAGE));
		assertThat(checker.check(json("Sales are rising at Acme inc.라고 발표했어요.",
			item("Acme Corp의 매출은 $15.3 billion이에요.", evidence)), SOURCE))
			.as("짧은 회사명 앞의 영문 문장도 검사한다").isEqualTo(new CheckOutcome.Failed(UpdateCheck.LANGUAGE));
		assertThat(checker.check(json("Sales are at lululemon athletica inc.라고 발표했어요.",
			item("Acme Corp의 매출은 $15.3 billion이에요.", evidence)), SOURCE))
			.isEqualTo(new CheckOutcome.Failed(UpdateCheck.LANGUAGE));
		assertThat(checker.check(json("Jack in the Box Inc.의 실적이 나왔어요.",
			item("Acme Corp의 매출은 $15.3 billion이에요.", evidence)), SOURCE))
			.isInstanceOf(CheckOutcome.Passed.class);
		assertThat(checker.check(json("회사는 I am a CEO.라고 밝혔어요.",
			item("Acme Corp의 매출은 $15.3 billion이에요.", evidence)), SOURCE))
			.isEqualTo(new CheckOutcome.Failed(UpdateCheck.LANGUAGE));
	}

	@Test
	@DisplayName("정한 JSON 스키마를 벗어나면 실패다")
	void failsOnSchemaError() {
		String valid = json("증자 방식이 정해졌어요.", item("증자 방식은 제3자배정증자예요.", "2. 증자방식: 제3자배정증자"));

		assertThat(checker.check("JSON 아님", SOURCE)).isEqualTo(new CheckOutcome.Failed(UpdateCheck.SCHEMA));
		assertThat(checker.check(valid.replace("\"terms\":[]", "\"terms\":[],\"opinion\":\"x\""), SOURCE))
			.isEqualTo(new CheckOutcome.Failed(UpdateCheck.SCHEMA));
		assertThat(checker.check(json("증자 방식이 정해졌어요."), SOURCE))
			.isEqualTo(new CheckOutcome.Failed(UpdateCheck.SCHEMA));
		assertThat(checker.check(json("가".repeat(81), item("증자 방식은 제3자배정증자예요.", "2. 증자방식: 제3자배정증자")),
			SOURCE)).isEqualTo(new CheckOutcome.Failed(UpdateCheck.SCHEMA));
	}

	static String json(String summary, String... items) {
		return "{\"summary\":\"" + summary + "\",\"items\":[" + String.join(",", items) + "],\"terms\":[]}";
	}

	static String item(String sentence, String evidence) {
		return "{\"sentence\":\"" + sentence + "\",\"evidence\":\"" + evidence + "\"}";
	}
}
