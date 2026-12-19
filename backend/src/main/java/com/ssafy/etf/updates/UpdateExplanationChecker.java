package com.ssafy.etf.updates;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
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
	/** 숫자 하나. 천 단위 쉼표와 소수점을 포함한다 */
	private static final Pattern NUMBER = Pattern.compile("(?<![\\d.])\\d+(?:[.,]\\d+)*");
	/** 날짜 하나. 숫자로 쪼개지 않고 표기 그대로 대조한다(예: {@code 2026-01-02}, {@code 2026년 1월 2일}) */
	private static final Pattern DATE = Pattern.compile(
		"(?<!\\d)\\d{4}(?:[-./]\\d{1,2}[-./]\\d{1,2}|년\\s?\\d{1,2}월\\s?\\d{1,2}일)(?!\\d)");
	/** 숫자 바로 뒤(공백 하나까지)의 배수 단위. 긴 것부터 맞춘다 */
	private static final Pattern SCALE = Pattern.compile(
		"^\\s?(?:(천억|백억|십억|천만|백만|십만|조|억|만|천|trillion|billion|million|thousand|bn|mn)"
			+ "|([BMKT])(?![A-Za-z]))",
		Pattern.CASE_INSENSITIVE);
	/** 숫자(와 배수 단위) 뒤의 통화·비율 표시 */
	private static final Pattern SUFFIX_MARK = Pattern.compile(
		"^\\s?(%p|%|퍼센트|원|달러|유로|엔|위안|파운드|USD|KRW|EUR|JPY|CNY|GBP)");
	/** 숫자 앞의 통화 표시 */
	private static final Pattern PREFIX_MARK = Pattern.compile("(US\\$|\\$|₩|€|£|¥|USD|KRW|EUR|JPY|CNY|GBP)\\s?$");
	private static final Map<String, String> MARK_KINDS = Map.ofEntries(Map.entry("US$", "USD"),
		Map.entry("$", "USD"), Map.entry("달러", "USD"), Map.entry("USD", "USD"), Map.entry("₩", "KRW"),
		Map.entry("원", "KRW"), Map.entry("KRW", "KRW"), Map.entry("€", "EUR"), Map.entry("유로", "EUR"),
		Map.entry("EUR", "EUR"), Map.entry("¥", "JPY"), Map.entry("엔", "JPY"), Map.entry("JPY", "JPY"),
		Map.entry("위안", "CNY"), Map.entry("CNY", "CNY"), Map.entry("£", "GBP"), Map.entry("파운드", "GBP"),
		Map.entry("GBP", "GBP"), Map.entry("%", "%"), Map.entry("퍼센트", "%"), Map.entry("%p", "%p"));
	private static final Pattern HANGUL = Pattern.compile("\\p{IsHangul}");
	private static final Pattern LATIN_RUN = Pattern.compile("[A-Za-z][A-Za-z'’-]*(?:[ \\t]+[A-Za-z][A-Za-z'’-]*)*");
	private static final Set<String> UNIT_WORDS = Set.of("trillion", "billion", "million", "thousand", "bn", "mn");
	/** 회사명·제품명 안에 흔한 소문자 연결어(예: {@code Jack in the Box}). 대문자 낱말 사이에 있을 때만 세지 않는다 */
	/** 회사명 끝에 붙는 법인 표시. 이것으로 끝나는 영문 구간은 소문자 회사명(예: {@code lululemon athletica inc})까지 회사명으로 본다 */
	private static final Set<String> COMPANY_SUFFIXES = Set.of("inc", "corp", "corporation", "co", "company", "ltd",
		"llc", "plc", "holdings", "group", "ag", "sa", "nv", "se");
	/** 법인 표시 앞에서 회사명으로 보는 낱말 수(연결어는 세지 않는다) */
	private static final int COMPANY_NAME_WORDS = 3;
	private static final Set<String> NAME_CONNECTORS = Set.of("of", "the", "and", "in", "for", "on", "at", "de",
		"la", "a", "an");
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
		SourceIndex source = new SourceIndex(sourceText);
		List<UpdateExplanation.Item> kept = new ArrayList<>();
		boolean evidenceDropped = false;
		for (UpdateExplanation.Item item : explanation.items()) {
			String quoted = source.quote(item.evidence());
			if (quoted == null) {
				evidenceDropped = true;
			} else if (numbersFound(item.sentence(), List.of(quoted))) {
				// 저장하는 근거는 LLM이 낸 글이 아니라 원문에서 맞춘 구간이다. 화면에는 원문 그대로만 보인다
				kept.add(new UpdateExplanation.Item(item.sentence(), quoted));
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

	/** 근거 대조에서 빼는 글자: 공백, 표 구분자 {@code |}, 전처리가 붙인 {@code :} */
	private static boolean ignoredInEvidence(char character) {
		return Character.isWhitespace(character) || character == '|' || character == ':';
	}

	/** 원문 발췌에서 대조에서 빼는 글자를 지운 글과, 남은 글자마다 원문 위치 */
	private static final class SourceIndex {

		private final String source;
		private final String kept;
		private final int[] positions;

		SourceIndex(String source) {
			this.source = source;
			StringBuilder builder = new StringBuilder();
			int[] at = new int[source.length()];
			for (int index = 0; index < source.length(); index++) {
				if (!ignoredInEvidence(source.charAt(index))) {
					at[builder.length()] = index;
					builder.append(source.charAt(index));
				}
			}
			this.kept = builder.toString();
			this.positions = at;
		}

		/**
		 * 근거문장과 맞는 원문 구간. 표 구분자는 LLM에 보낸 꼴('항목: 값')로, 공백은 한 칸으로 바꾼다. 없거나 {@code ...}로 이은
		 * 근거면 {@code null}
		 */
		String quote(String evidence) {
			if (evidence.contains("...") || evidence.contains("…")) {
				return null;
			}
			StringBuilder normalized = new StringBuilder();
			for (int index = 0; index < evidence.length(); index++) {
				if (!ignoredInEvidence(evidence.charAt(index))) {
					normalized.append(evidence.charAt(index));
				}
			}
			int start = normalized.isEmpty() ? -1 : kept.indexOf(normalized.toString());
			if (start < 0) {
				return null;
			}
			String span = source.substring(positions[start], positions[start + normalized.length() - 1] + 1);
			return SourceTablePreprocessor.toLlmInput(span).replaceAll("\\s+", " ").strip();
		}
	}

	/**
	 * 문장의 숫자·날짜마다 근거문장 중 하나에 같은 것이 있는가. 숫자는 표기와 배수 단위가 같아야 하고, 통화·비율 표시는
	 * 양쪽에 다 있을 때만 같아야 한다(표 칸처럼 근거에 표시가 없는 숫자가 많아서다).
	 */
	private static boolean numbersFound(String sentence, List<String> evidences) {
		List<NumberToken> evidenceNumbers = evidences.stream().flatMap(evidence -> numbers(evidence).stream()).toList();
		return numbers(sentence).stream().allMatch(number -> evidenceNumbers.stream().anyMatch(number::matches));
	}

	/**
	 * 글에 나온 숫자와 날짜.
	 * @param value 숫자 표기(예: {@code 15.3}, {@code 2,760,691}) 또는 공백을 뺀 날짜 표기
	 * @param scale 배수 단위(소문자). 없으면 빈 글
	 * @param mark 통화·비율 종류(예: {@code USD}, {@code %}). 없으면 빈 글
	 */
	record NumberToken(String value, String scale, String mark) {

		boolean matches(NumberToken evidence) {
			return value.equals(evidence.value) && scale.equals(evidence.scale)
				&& (mark.isEmpty() || evidence.mark.isEmpty() || mark.equals(evidence.mark));
		}
	}

	static List<NumberToken> numbers(String text) {
		List<NumberToken> numbers = new ArrayList<>();
		Matcher date = DATE.matcher(text);
		StringBuilder rest = new StringBuilder();
		while (date.find()) {
			numbers.add(new NumberToken(date.group().replaceAll("\\s", ""), "", "date"));
			date.appendReplacement(rest, " ");
		}
		date.appendTail(rest);
		String withoutDates = rest.toString();
		Matcher matcher = NUMBER.matcher(withoutDates);
		while (matcher.find()) {
			String after = withoutDates.substring(matcher.end());
			Matcher scale = SCALE.matcher(after);
			String unit = "";
			if (scale.find()) {
				unit = (scale.group(1) != null ? scale.group(1) : scale.group(2)).toLowerCase(Locale.ROOT);
				after = after.substring(scale.end());
			}
			Matcher suffix = SUFFIX_MARK.matcher(after);
			Matcher prefix = PREFIX_MARK.matcher(withoutDates.substring(0, matcher.start()));
			String mark = "";
			if (suffix.find()) {
				mark = MARK_KINDS.get(suffix.group(1));
			} else if (prefix.find()) {
				mark = MARK_KINDS.get(prefix.group(1));
			}
			numbers.add(new NumberToken(matcher.group(), unit, mark));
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

	/**
	 * 대문자로 시작하는 두 낱말 사이에 연결어만 이어진 자리인가(예: {@code Jack in the Box}의 {@code in}·{@code the}).
	 * 회사명 목록이 없어서, 연결어는 이렇게 대문자 낱말 사이에 있을 때만 회사명 안으로 본다.
	 */
	private static boolean insideName(String[] words, int index) {
		if (!NAME_CONNECTORS.contains(words[index])) {
			return false;
		}
		int before = index - 1;
		while (before >= 0 && NAME_CONNECTORS.contains(words[before])) {
			before--;
		}
		int after = index + 1;
		while (after < words.length && NAME_CONNECTORS.contains(words[after])) {
			after++;
		}
		return before >= 0 && after < words.length && Character.isUpperCase(words[before].charAt(0))
			&& Character.isUpperCase(words[after].charAt(0));
	}

	/**
	 * 법인 표시(마지막 낱말) 앞 회사명이 시작하는 자리. 법인 표시 바로 앞 낱말과 대소문자 꼴이 같은 낱말을 최대
	 * {@link #COMPANY_NAME_WORDS}개까지 회사명으로 본다. 연결어는 대문자 회사명 안(앞뒤가 대문자 낱말)일 때만 넘는다.
	 * 예: {@code Sales are rising at Acme Inc}는 {@code Acme}만, {@code lululemon athletica inc}는 두 낱말 모두,
	 * {@code Jack in the Box Inc}는 {@code Jack in the Box}가 회사명이다.
	 */
	private static int companyNameStart(String[] words) {
		int start = words.length - 1;
		if (start == 0) {
			return 0;
		}
		boolean upper = Character.isUpperCase(words[start - 1].charAt(0));
		int nameWords = 0;
		while (start > 0 && nameWords < COMPANY_NAME_WORDS) {
			String word = words[start - 1];
			if (NAME_CONNECTORS.contains(word)) {
				int before = start - 1;
				while (before > 0 && NAME_CONNECTORS.contains(words[before - 1])) {
					before--;
				}
				if (!upper || nameWords == 0 || before == 0 || !Character.isUpperCase(words[before - 1].charAt(0))) {
					break;
				}
				start = before;
				continue;
			}
			if (Character.isUpperCase(word.charAt(0)) != upper) {
				break;
			}
			start--;
			nameWords++;
		}
		return start;
	}

	private static boolean isEnglishSentence(String text) {
		if (!HANGUL.matcher(text).find()) {
			return true;
		}
		Matcher run = LATIN_RUN.matcher(text);
		while (run.find()) {
			String[] words = run.group().split("[ \\t]+");
			if (COMPANY_SUFFIXES.contains(words[words.length - 1].toLowerCase(Locale.ROOT))) {
				// 법인 표시와 그 앞 회사명만 빼고, 그 앞은 그대로 검사한다
				words = java.util.Arrays.copyOf(words, companyNameStart(words));
				if (words.length == 0) {
					continue;
				}
			}
			long lowercase = 0;
			for (int index = 0; index < words.length; index++) {
				String word = words[index];
				if (Character.isLowerCase(word.charAt(0)) && !UNIT_WORDS.contains(word.toLowerCase(Locale.ROOT))
					&& !insideName(words, index)) {
					lowercase++;
				}
			}
			if (words.length >= ENGLISH_RUN_WORDS && lowercase >= ENGLISH_RUN_LOWERCASE_WORDS) {
				return true;
			}
		}
		return false;
	}
}
