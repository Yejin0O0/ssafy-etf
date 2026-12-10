package com.ssafy.etf.riskprofile;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;

import tools.jackson.databind.json.JsonMapper;

/**
 * 투자성향 테스트 문항·선택지·채점 기준 (MVP-T02, ADR 0020). 원본은 {@code docs/design/risk-profile-content.md}이고
 * {@code riskprofile/questions.json}은 그 문서를 옮긴 것이다. 문구를 바꿀 때는 문서를 먼저 고친다.
 *
 * @param questionVersion 지금 문항 버전 (GLOSSARY 문항 버전)
 * @param questions 문항 ID 순서(q01~q11)
 */
public record RiskProfileQuestions(int questionVersion, List<Question> questions) {

	private static final String RESOURCE = "/riskprofile/questions.json";

	public RiskProfileQuestions {
		questions = List.copyOf(questions);
	}

	/** 클래스패스의 JSON 리소스를 읽는다 */
	public static RiskProfileQuestions load() {
		try (InputStream input = RiskProfileQuestions.class.getResourceAsStream(RESOURCE)) {
			if (input == null) {
				throw new IllegalStateException("투자성향 테스트 문항 리소스가 없다: " + RESOURCE);
			}
			return JsonMapper.builder().build().readValue(input, RiskProfileQuestions.class);
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
	}

	/**
	 * 표시 순서로 섞은 사본 (risk-profile-content.md 2절). 판정 문항과 그 선택지를 섞고, 맨 아래 고정 선택지는 끝에 둔다. 보조 문항은
	 * 문서 순서대로 마지막에 두고 선택지를 섞지 않는다.
	 */
	public RiskProfileQuestions shuffled(Random random) {
		List<Question> typeQuestions = new ArrayList<>();
		List<Question> supportQuestions = new ArrayList<>();
		for (Question question : questions) {
			if (question.isTypeQuestion()) {
				typeQuestions.add(question.withShuffledOptions(random));
			} else {
				supportQuestions.add(question);
			}
		}
		Collections.shuffle(typeQuestions, random);
		typeQuestions.addAll(supportQuestions);
		return new RiskProfileQuestions(questionVersion, typeQuestions);
	}

	/**
	 * 문항 하나.
	 *
	 * @param axis 판정 문항의 성향 축(SWING 가격이 출렁일 때, BASKET 담는 방식, PAYOUT 받는 방식). 보조 문항이면 null
	 * @param support 보조 문항이 채우는 값(INVESTMENT_PERIOD, INTEREST_TOPIC). 판정 문항이면 null
	 */
	public record Question(String questionId, String axis, String support, String text, List<Option> options) {

		public Question {
			options = List.copyOf(options);
		}

		private Question withShuffledOptions(Random random) {
			List<Option> shuffled = new ArrayList<>(options.stream().filter(option -> !option.pinnedLast()).toList());
			Collections.shuffle(shuffled, random);
			shuffled.addAll(options.stream().filter(Option::pinnedLast).toList());
			return new Question(questionId, axis, support, text, shuffled);
		}

		/** 유형 판정 문항이면 true, 추천 보조 문항이면 false */
		public boolean isTypeQuestion() {
			return axis != null;
		}
	}

	/**
	 * 선택지 하나.
	 *
	 * @param side 판정 문항에서 이 선택지가 가리키는 축의 쪽(S/D, M/T, I/G). 보조 문항이면 null
	 * @param value 보조 문항에서 이 선택지의 값(투자 기간, 관심 분야). 판정 문항이면 null
	 * @param pinnedLast 섞어도 맨 아래에 두는 선택지('잘 모르겠다'). JSON에 없으면 false
	 */
	public record Option(String optionId, String text, String side, String value, Boolean pinnedLast) {

		public Option {
			pinnedLast = Boolean.TRUE.equals(pinnedLast);
		}
	}
}
