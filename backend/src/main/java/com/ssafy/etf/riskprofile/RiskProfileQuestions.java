package com.ssafy.etf.riskprofile;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

import com.ssafy.etf.global.exception.BusinessException;
import com.ssafy.etf.global.exception.CommonErrorCode;

import tools.jackson.databind.json.JsonMapper;

/**
 * 투자성향 테스트 문항·선택지·채점 기준 (MVP-T02, ADR 0020). 원본은 {@code docs/design/risk-profile-content.md}이고
 * {@code riskprofile/questions.json}은 그 문서를 옮긴 것이다. 문구를 바꿀 때는 문서를 먼저 고친다.
 *
 * @param questionVersion 지금 문항 버전 (GLOSSARY 문항 버전)
 * @param questions 문항 ID 순서(q01~q11)
 * @param axisReasons 축별 근거 문장. 키는 판정값(S, D, M, T, I, G)이고 아직 정하지 않은 문장은 없다
 */
public record RiskProfileQuestions(int questionVersion, List<Question> questions, Map<String, String> axisReasons) {

	private static final String RESOURCE = "/riskprofile/questions.json";
	/** 축 판정 순서이자 유형 코드를 잇는 순서 */
	private static final List<String> AXES = List.of("SWING", "BASKET", "PAYOUT");
	private static final String SWING = "SWING";
	/** 흔들림 축의 거부권 문항 (MVP-T04) */
	private static final String SWING_VETO_QUESTION = "q03";
	private static final String CAUTIOUS = "S";
	private static final Map<String, Integer> TYPE_LIMITS = Map.of("S", 2, "D", 1);
	private static final Map<String, Integer> PERIOD_LIMITS = Map.of("1년 안", 4, "1~3년", 3, "3년+", 1);

	public RiskProfileQuestions {
		questions = List.copyOf(questions);
		axisReasons = axisReasons == null ? Map.of() : Map.copyOf(axisReasons);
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
		return new RiskProfileQuestions(questionVersion, typeQuestions, axisReasons);
	}

	/**
	 * 제출을 검증한다 (MVP-T04 보충: 문항 버전과 제출 검증). 지금 문항 버전 하나만 채점한다.
	 *
	 * @return 문항 ID → 선택지 ID
	 * @throws BusinessException 문항 버전이 다르면 {@code RISK_PROFILE_QUESTION_VERSION_CHANGED}. 빠진 문항, 같은 문항 두 번, 그 문항의
	 *     선택지가 아닌 답이면 {@code INVALID_INPUT}
	 */
	public Map<String, String> validate(int submittedVersion, List<RiskProfileAnswer> answers) {
		if (submittedVersion != questionVersion) {
			throw new BusinessException(RiskProfileErrorCode.RISK_PROFILE_QUESTION_VERSION_CHANGED,
				"제출한 문항 버전 %d이 지금 문항 버전 %d과 다릅니다.".formatted(submittedVersion, questionVersion));
		}
		Map<String, String> byQuestion = new LinkedHashMap<>();
		for (RiskProfileAnswer answer : answers) {
			Question question = questions.stream()
				.filter(candidate -> candidate.questionId().equals(answer.questionId()))
				.findFirst()
				.orElseThrow(() -> invalid("없는 문항입니다: " + answer.questionId()));
			if (question.options().stream().noneMatch(option -> option.optionId().equals(answer.optionId()))) {
				throw invalid(answer.questionId() + "의 선택지가 아닙니다: " + answer.optionId());
			}
			if (byQuestion.putIfAbsent(answer.questionId(), answer.optionId()) != null) {
				throw invalid("같은 문항에 답이 두 번 왔습니다: " + answer.questionId());
			}
		}
		if (byQuestion.size() != questions.size()) {
			throw invalid("모든 문항에 답해야 합니다.");
		}
		return byQuestion;
	}

	private static BusinessException invalid(String detail) {
		return new BusinessException(CommonErrorCode.INVALID_INPUT, detail);
	}

	/**
	 * 답을 채점한다 (MVP-T04). 축마다 3문항 다수결이고, 흔들림 축은 q03이 S('잘 모르겠다' 포함)면 S다. 보조 문항은 유형을 바꾸지 않고
	 * 투자 기간·관심 분야가 된다. 위험 한도 = max(유형 한도, 기간 한도)다.
	 *
	 * @param answers 문항 ID → 선택지 ID. 11문항이 모두 이 문항의 선택지로 있다고 본다(검증은 {@link #validate})
	 */
	public RiskProfileScore score(Map<String, String> answers) {
		Map<String, Integer> sideVotes = new LinkedHashMap<>();
		String swingVeto = null;
		String investmentPeriod = null;
		String interestTopic = null;
		for (Question question : questions) {
			Option picked = question.option(answers.get(question.questionId()));
			if (question.isTypeQuestion()) {
				sideVotes.merge(picked.side(), 1, Integer::sum);
				if (question.questionId().equals(SWING_VETO_QUESTION) && picked.side().equals(CAUTIOUS)) {
					swingVeto = CAUTIOUS;
				}
			} else if (question.support().equals("INVESTMENT_PERIOD")) {
				investmentPeriod = picked.value();
			} else {
				interestTopic = picked.value();
			}
		}
		List<String> sides = new ArrayList<>();
		for (String axis : AXES) {
			sides.add(axis.equals(SWING) && swingVeto != null ? swingVeto : majority(axis, sideVotes));
		}
		return toScore(String.join("-", sides), investmentPeriod, interestTopic);
	}

	/**
	 * 응답 로그에 저장한 첫 채점 값으로 결과를 다시 만든다 (MVP-T04 보충: 재전송). 지금 선택지로 다시 채점하지 않아, 그사이 문항이
	 * 바뀌어도 첫 결과와 같다. 축별 근거 문장만 지금 콘텐츠를 쓴다.
	 */
	public RiskProfileScore replay(String profileType, String investmentPeriod, String interestTopic, int riskLimit) {
		return new RiskProfileScore(profileType, investmentPeriod, interestTopic, riskLimit, axesOf(profileType));
	}

	/**
	 * 저장한 회원 결과로 결과를 다시 만든다 (MVP-T06, MVP-T12). 위험 한도와 근거 문장은 저장하지 않으므로 유형·투자 기간으로 다시
	 * 계산한다. 저장된 문항 버전이 지금과 다르면 근거 문장은 null이다.
	 *
	 * @param questionVersion 저장된 문항 버전
	 */
	public RiskProfileScore restore(String profileType, String investmentPeriod, String interestTopic,
		int questionVersion) {
		boolean sameVersion = questionVersion == this.questionVersion;
		return new RiskProfileScore(profileType, investmentPeriod, interestTopic,
			riskLimitOf(profileType, investmentPeriod), axesOf(profileType, sameVersion));
	}

	/**
	 * 비회원이 브라우저에 저장한 결과로 결과를 다시 만든다 (MVP-L03 보충: 비회원 추천 입력). 세 값이 지금 문항의 선택지에서 나올 수
	 * 있는 값인지 검증하고 위험 한도는 유형·투자 기간으로 다시 계산한다. 원래 테스트 결과와 같다고 인증하지는 않는다.
	 *
	 * @param profileType 유형 코드 (예: S-M-I)
	 * @throws BusinessException 값이 없거나 허용되지 않은 값이면 {@code INVALID_INPUT}
	 */
	public RiskProfileScore verifyGuestResult(String profileType, String investmentPeriod, String interestTopic) {
		if (!profileTypes().contains(profileType)) {
			throw invalid("허용되지 않은 유형입니다: " + profileType);
		}
		if (!supportValues("INVESTMENT_PERIOD").contains(investmentPeriod)) {
			throw invalid("허용되지 않은 투자 기간입니다: " + investmentPeriod);
		}
		if (!supportValues("INTEREST_TOPIC").contains(interestTopic)) {
			throw invalid("허용되지 않은 관심 분야입니다: " + interestTopic);
		}
		return toScore(profileType, investmentPeriod, interestTopic);
	}

	/** 지금 문항으로 나올 수 있는 유형 코드 전부 */
	private List<String> profileTypes() {
		List<String> types = List.of("");
		for (String axis : AXES) {
			List<String> sides = questions.stream()
				.filter(question -> axis.equals(question.axis()))
				.flatMap(question -> question.options().stream())
				.map(Option::side)
				.distinct()
				.toList();
			types = types.stream()
				.flatMap(prefix -> sides.stream().map(side -> prefix.isEmpty() ? side : prefix + "-" + side))
				.toList();
		}
		return types;
	}

	private List<String> supportValues(String support) {
		return questions.stream()
			.filter(question -> support.equals(question.support()))
			.flatMap(question -> question.options().stream())
			.map(Option::value)
			.toList();
	}

	private RiskProfileScore toScore(String profileType, String investmentPeriod, String interestTopic) {
		return replay(profileType, investmentPeriod, interestTopic, riskLimitOf(profileType, investmentPeriod));
	}

	/** 위험 한도 = max(유형 한도, 기간 한도) (design/risk-level.md 2절) */
	private static int riskLimitOf(String profileType, String investmentPeriod) {
		Integer typeLimit = TYPE_LIMITS.get(profileType.split("-")[0]);
		Integer periodLimit = PERIOD_LIMITS.get(investmentPeriod);
		if (typeLimit == null || periodLimit == null) {
			throw new IllegalStateException("위험 한도를 계산할 수 없는 유형·투자 기간: " + profileType + ", "
				+ investmentPeriod);
		}
		return Math.max(typeLimit, periodLimit);
	}

	private List<RiskProfileScore.Axis> axesOf(String profileType) {
		return axesOf(profileType, true);
	}

	private List<RiskProfileScore.Axis> axesOf(String profileType, boolean withReasons) {
		String[] sides = profileType.split("-");
		List<RiskProfileScore.Axis> axes = new ArrayList<>();
		for (int i = 0; i < AXES.size(); i++) {
			String reason = withReasons ? axisReasons.get(sides[i]) : null;
			axes.add(new RiskProfileScore.Axis(AXES.get(i), sides[i], reason));
		}
		return axes;
	}

	private String majority(String axis, Map<String, Integer> sideVotes) {
		List<String> sides = questions.stream()
			.filter(question -> axis.equals(question.axis()))
			.flatMap(question -> question.options().stream())
			.map(Option::side)
			.distinct()
			.toList();
		// 축마다 3문항이고 판정값은 둘이라 동점이 없다
		return sideVotes.getOrDefault(sides.get(0), 0) > sideVotes.getOrDefault(sides.get(1), 0) ? sides.get(0)
			: sides.get(1);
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

		private Option option(String optionId) {
			return options.stream()
				.filter(option -> option.optionId().equals(optionId))
				.findFirst()
				.orElseThrow(() -> new IllegalArgumentException(questionId + "의 선택지가 아니다: " + optionId));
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
