package com.ssafy.etf.updates;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * 소식 해설 규칙 검사 1~5 (UPD-06 보충 '검사'). 6(검사용 LLM)은 {@link UpdateExplainService}가 이 검사를 통과한 해설로 부른다.
 * <ol>
 *   <li>스키마: updates-content.md 5절. 필드가 더 있거나 개수·길이를 넘으면 실패다.</li>
 *   <li>근거 대조: 공백과 표 구분자({@code |}, 전처리가 붙인 {@code :})를 뺀 부분 문자열로 원문 발췌와 대조한다. {@code ...}로 이은 근거문장은
 *   실패다. 항목만 버린다.</li>
 *   <li>숫자 대조: 문장의 숫자마다 근거문장에 같은 숫자 표기와 같은 배수 단위(억·billion 등)가 있어야 한다. 항목만 버린다. 한줄요약은 남은 항목의
 *   근거문장 중 하나와 대조하고, 없으면 시도 실패다.</li>
 *   <li>금지 표현: 한줄요약·항목 문장·용어 풀이에서 법률 용어 예외를 지운 뒤 부분 문자열로 찾는다. 근거문장은 보지 않는다.</li>
 *   <li>언어: 한글이 없는 글, 또는 소문자로 시작하는 영문 낱말 둘 이상을 포함해 영문 낱말 셋 이상이 이어진 글은 영문 문장으로 본다. 회사명·티커·통화
 *   기호·단위 약어(billion 등)는 이 기준에 걸리지 않는다.</li>
 * </ol>
 * 2·3에 걸린 항목만 버리고, 남은 항목이 없으면 시도 실패다. 이때 검사 이름은 근거 대조에 걸린 항목이 있으면 근거 대조, 아니면 숫자 대조다.
 */
public class UpdateExplanationChecker {

	static final int MAX_SUMMARY_LENGTH = 80;
	static final int MAX_ITEMS = 3;
	static final int MAX_TERMS = 2;

	private static final JsonMapper JSON = JsonMapper.builder().build();
	private static final Set<String> ROOT_FIELDS = Set.of("summary", "items", "terms");
	private static final Set<String> ITEM_FIELDS = Set.of("sentence", "evidence");
	private static final Set<String> TERM_FIELDS = Set.of("term", "description");
	private static final Pattern IGNORED_IN_EVIDENCE = Pattern.compile("[\\s|:]+");
	/** 숫자 하나. 천 단위 쉼표와 소수점을 포함한다 */
	private static final Pattern NUMBER = Pattern.compile("(?<![\\d.])\\d+(?:[.,]\\d+)*");
	/** 숫자 바로 뒤(공백 하나까지)의 배수 단위. 긴 것부터 맞춘다 */
	private static final Pattern SCALE = Pattern.compile(
		"^\\s?(천억|백억|십억|천만|백만|십만|조|억|만|천|trillion|billion|million|thousand|bn|mn)"
			+ "|^([BMKT])(?![A-Za-z])",
		Pattern.CASE_INSENSITIVE);
	private static final Pattern HANGUL = Pattern.compile("\\p{IsHangul}");
	private static final Pattern LATIN_RUN = Pattern.compile("[A-Za-z][A-Za-z'’-]*(?:[ \\t]+[A-Za-z][A-Za-z'’-]*)*");
	private static final Set<String> UNIT_WORDS = Set.of("trillion", "billion", "million", "thousand", "bn", "mn");
	private static final int ENGLISH_RUN_WORDS = 3;
	private static final int ENGLISH_RUN_LOWERCASE_WORDS = 2;

	private final UpdateExplanationRules rules;

	public UpdateExplanationChecker(UpdateExplanationRules rules) {
		this.rules = rules;
	}

	/** 규칙 검사 결과 */
	public sealed interface CheckOutcome {

		/**
		 * @param explanation 통과한 항목만 남긴 해설
		 * @param droppedItemCount 근거·숫자 대조로 버린 항목 수
		 */
		record Passed(UpdateExplanation explanation, int droppedItemCount) implements CheckOutcome {
		}

		record Failed(UpdateCheck check) implements CheckOutcome {
		}
	}

	/**
	 * @param response LLM이 낸 JSON 글
	 * @param sourceText 원문 발췌(전처리 전)
	 */
	public CheckOutcome check(String response, String sourceText) {
		UpdateExplanation explanation = parse(response);
		if (explanation == null) {
			return new CheckOutcome.Failed(UpdateCheck.SCHEMA);
		}
		String normalizedSource = normalizeEvidence(sourceText);
		List<UpdateExplanation.Item> kept = new ArrayList<>();
		boolean evidenceDropped = false;
		for (UpdateExplanation.Item item : explanation.items()) {
			if (!evidenceFound(item.evidence(), normalizedSource)) {
				evidenceDropped = true;
			} else if (numbersFound(item.sentence(), List.of(item.evidence()))) {
				kept.add(item);
			}
		}
		if (kept.isEmpty()) {
			return new CheckOutcome.Failed(evidenceDropped ? UpdateCheck.EVIDENCE : UpdateCheck.NUMBER);
		}
		if (!numbersFound(explanation.summary(), kept.stream().map(UpdateExplanation.Item::evidence).toList())) {
			return new CheckOutcome.Failed(UpdateCheck.NUMBER);
		}
		UpdateExplanation result = new UpdateExplanation(explanation.summary(), kept, explanation.terms());
		List<String> texts = writtenTexts(result);
		if (texts.stream().anyMatch(this::hasForbiddenExpression)) {
			return new CheckOutcome.Failed(UpdateCheck.FORBIDDEN);
		}
		if (texts.stream().anyMatch(UpdateExplanationChecker::isEnglishSentence)) {
			return new CheckOutcome.Failed(UpdateCheck.LANGUAGE);
		}
		return new CheckOutcome.Passed(result, explanation.items().size() - kept.size());
	}

	/** 한줄요약·항목 문장·용어 풀이. 근거문장과 용어 이름은 원문 그대로라 넣지 않는다 */
	private static List<String> writtenTexts(UpdateExplanation explanation) {
		List<String> texts = new ArrayList<>();
		texts.add(explanation.summary());
		explanation.items().forEach(item -> texts.add(item.sentence()));
		explanation.terms().forEach(term -> texts.add(term.description()));
		return texts;
	}

	private static UpdateExplanation parse(String response) {
		JsonNode root;
		try {
			root = JSON.readTree(response);
		} catch (JacksonException e) {
			return null;
		}
		if (!hasExactly(root, ROOT_FIELDS) || !root.get("items").isArray() || !root.get("terms").isArray()) {
			return null;
		}
		String summary = text(root, "summary");
		if (summary == null || summary.codePointCount(0, summary.length()) > MAX_SUMMARY_LENGTH
			|| summary.contains("\n")) {
			return null;
		}
		List<UpdateExplanation.Item> items = new ArrayList<>();
		for (JsonNode node : root.get("items")) {
			String sentence = hasExactly(node, ITEM_FIELDS) ? text(node, "sentence") : null;
			String evidence = sentence == null ? null : text(node, "evidence");
			if (evidence == null) {
				return null;
			}
			items.add(new UpdateExplanation.Item(sentence, evidence));
		}
		List<UpdateExplanation.Term> terms = new ArrayList<>();
		for (JsonNode node : root.get("terms")) {
			String term = hasExactly(node, TERM_FIELDS) ? text(node, "term") : null;
			String description = term == null ? null : text(node, "description");
			if (description == null) {
				return null;
			}
			terms.add(new UpdateExplanation.Term(term, description));
		}
		if (items.isEmpty() || items.size() > MAX_ITEMS || terms.size() > MAX_TERMS) {
			return null;
		}
		return new UpdateExplanation(summary.strip(), items, terms);
	}

	private static boolean hasExactly(JsonNode node, Set<String> fields) {
		return node != null && node.isObject() && node.size() == fields.size()
			&& fields.stream().allMatch(node::has);
	}

	/** 비어 있지 않은 문자열 값. 아니면 {@code null} */
	private static String text(JsonNode node, String field) {
		JsonNode value = node.get(field);
		return value != null && value.isString() && !value.asString().isBlank() ? value.asString() : null;
	}

	private static boolean evidenceFound(String evidence, String normalizedSource) {
		if (evidence.contains("...") || evidence.contains("…")) {
			return false;
		}
		String normalized = normalizeEvidence(evidence);
		return !normalized.isEmpty() && normalizedSource.contains(normalized);
	}

	private static String normalizeEvidence(String text) {
		return IGNORED_IN_EVIDENCE.matcher(text).replaceAll("");
	}

	/** 문장의 숫자마다 근거문장 중 하나에 같은 숫자 표기와 같은 배수 단위가 있는가 */
	private static boolean numbersFound(String sentence, List<String> evidences) {
		List<String> evidenceNumbers = evidences.stream().flatMap(evidence -> numbers(evidence).stream()).toList();
		return evidenceNumbers.containsAll(numbers(sentence));
	}

	/** 글에 나온 숫자. '숫자 배수단위' 꼴로 센다(예: {@code 15.3 billion}, {@code 2,760,691}) */
	static List<String> numbers(String text) {
		List<String> numbers = new ArrayList<>();
		Matcher matcher = NUMBER.matcher(text);
		while (matcher.find()) {
			Matcher scale = SCALE.matcher(text.substring(matcher.end()));
			String unit = "";
			if (scale.find()) {
				unit = (scale.group(1) != null ? scale.group(1) : scale.group(2)).toLowerCase(Locale.ROOT);
			}
			numbers.add(matcher.group() + " " + unit);
		}
		return numbers;
	}

	private boolean hasForbiddenExpression(String text) {
		String lowered = text.toLowerCase(Locale.ROOT);
		for (String exception : rules.legalTermExceptions()) {
			lowered = lowered.replace(exception.toLowerCase(Locale.ROOT), " ");
		}
		String checked = lowered;
		return rules.forbidden().stream().anyMatch(forbidden -> checked.contains(forbidden.expression()));
	}

	private static boolean isEnglishSentence(String text) {
		if (!HANGUL.matcher(text).find()) {
			return true;
		}
		Matcher run = LATIN_RUN.matcher(text);
		while (run.find()) {
			String[] words = run.group().split("[ \\t]+");
			long lowercase = java.util.Arrays.stream(words)
				.filter(word -> Character.isLowerCase(word.charAt(0)))
				.filter(word -> !UNIT_WORDS.contains(word.toLowerCase(Locale.ROOT))).count();
			if (words.length >= ENGLISH_RUN_WORDS && lowercase >= ENGLISH_RUN_LOWERCASE_WORDS) {
				return true;
			}
		}
		return false;
	}
}
