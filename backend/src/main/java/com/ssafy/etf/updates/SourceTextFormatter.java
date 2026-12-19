package com.ssafy.etf.updates;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 공시 원문(DART XML, HTML)을 원문 발췌용 글로 바꾼다. 글자는 고치지 않고 태그만 뺀다.
 * <ul>
 *   <li>표의 행은 한 줄, 칸은 {@code " | "}로 잇는다. 해설 배치(UPD-06)가 이 구분자로 표를 '항목: 값' 줄로 바꾼다.</li>
 *   <li>빈 칸은 {@code -}로 남겨 칸의 자리를 지킨다. 칸마다 붙는 구분자 때문에 행 끝에 생기는 빈 항목만 뺀다.</li>
 *   <li>문단·줄바꿈 태그는 줄을 나눈다. 칸 안의 문단은 공백으로 이어 행을 나누지 않는다. 줄 안의 연속 공백은 하나로 줄이고 빈 줄은 뺀다.</li>
 *   <li>스크립트·스타일은 뺀다. HTML 엔터티는 풀어 쓴다.</li>
 * </ul>
 */
public final class SourceTextFormatter {

	/** 원문 발췌 최대 길이(ERD 9절 {@code update_source_text}) */
	public static final int MAX_EXCERPT = 5000;

	private static final String CELL = " | ";
	private static final Pattern DROPPED = Pattern.compile("(?is)<(script|style)[^>]*>.*?</\\1\\s*>");
	private static final Pattern COMMENT = Pattern.compile("(?s)<!--.*?-->");
	/** 칸 하나. 닫는 태그가 빠진 칸이 다음 행까지 먹지 않게 칸·행·표 태그를 넘지 않는다 */
	private static final Pattern CELL_CONTENT = Pattern.compile(
		"(?is)(<(td|th|te|tu)\\b[^>]*>)((?:(?!</?(?:td|th|te|tu|tr|table)\\b).)*?)(</\\2\\s*>)");
	private static final Pattern CELL_END = Pattern.compile("(?i)</(td|th|te|tu)\\s*>");
	private static final Pattern LINE_BREAK = Pattern.compile(
		"(?i)<br\\s*/?>|</?(tr|p|div|table|title|h[1-6]|li|pre|section|body|document-name)\\b[^>]*>");
	private static final Pattern TAG = Pattern.compile("<[^>]*>");
	private static final Pattern NUMERIC_ENTITY = Pattern.compile("&#(?:([0-9]{1,7})|[xX]([0-9a-fA-F]{1,6}));");
	private static final Pattern SPACES = Pattern.compile("[ \\t\\u00A0\\u3000]+");
	private static final Map<String, String> ENTITIES = Map.of("&nbsp;", " ", "&lt;", "<", "&gt;", ">",
		"&quot;", "\"", "&apos;", "'", "&#39;", "'");

	private SourceTextFormatter() {
		// 인스턴스를 만들지 않는다
	}

	public static String toText(String markup) {
		String text = DROPPED.matcher(markup).replaceAll(" ");
		text = COMMENT.matcher(text).replaceAll(" ");
		text = joinCellParagraphs(text);
		text = CELL_END.matcher(text).replaceAll(CELL);
		text = LINE_BREAK.matcher(text).replaceAll("\n");
		text = TAG.matcher(text).replaceAll(" ");
		text = unescape(text);
		List<String> lines = new ArrayList<>();
		for (String line : text.split("\\R")) {
			String cleaned = cleanLine(line);
			if (!cleaned.isEmpty()) {
				lines.add(cleaned);
			}
		}
		return String.join("\n", lines);
	}

	/** 최대 길이에서 자른다 */
	public static String truncate(String text) {
		return text.length() <= MAX_EXCERPT ? text : text.substring(0, MAX_EXCERPT);
	}

	/** 칸 안의 문단·줄바꿈 태그를 공백으로 바꾼다. 행 경계({@code <tr>})만 줄을 나누게 한다 */
	private static String joinCellParagraphs(String text) {
		Matcher matcher = CELL_CONTENT.matcher(text);
		StringBuilder builder = new StringBuilder();
		while (matcher.find()) {
			String content = LINE_BREAK.matcher(matcher.group(3)).replaceAll(" ");
			matcher.appendReplacement(builder,
				Matcher.quoteReplacement(matcher.group(1) + content + matcher.group(4)));
		}
		matcher.appendTail(builder);
		return builder.toString();
	}

	private static String cleanLine(String line) {
		String collapsed = SPACES.matcher(line).replaceAll(" ").strip();
		List<String> cells = new ArrayList<>(List.of(collapsed.split("\\s*\\|\\s*", -1)));
		// 칸 끝마다 구분자가 붙으므로 행 끝의 구분자 하나가 만든 빈 항목만 뺀다. 나머지 빈 칸은 자리를 지키려고 '-'로 남긴다
		if (collapsed.endsWith("|")) {
			cells.removeLast();
		}
		if (cells.stream().allMatch(String::isBlank)) {
			return "";
		}
		return String.join(CELL, cells.stream().map(cell -> cell.isBlank() ? "-" : cell.strip()).toList());
	}

	private static String unescape(String text) {
		String result = text;
		for (Map.Entry<String, String> entity : ENTITIES.entrySet()) {
			result = result.replace(entity.getKey(), entity.getValue());
		}
		Matcher matcher = NUMERIC_ENTITY.matcher(result);
		StringBuilder builder = new StringBuilder();
		while (matcher.find()) {
			int code = matcher.group(1) != null ? Integer.parseInt(matcher.group(1))
				: Integer.parseInt(matcher.group(2), 16);
			// 문자로 쓸 수 없는 번호는 그대로 둔다(잘못된 원문 하나로 수집이 멈추지 않게)
			String replacement = Character.isValidCodePoint(code) && !Character.isSurrogate((char)code)
				? new String(Character.toChars(code)) : matcher.group();
			matcher.appendReplacement(builder, Matcher.quoteReplacement(replacement));
		}
		matcher.appendTail(builder);
		// &amp;는 마지막에 풀어 '&amp;lt;'가 '<'로 두 번 풀리지 않게 한다
		return builder.toString().replace("&amp;", "&");
	}
}
