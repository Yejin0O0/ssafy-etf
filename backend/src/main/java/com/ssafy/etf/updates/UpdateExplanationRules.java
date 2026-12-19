package com.ssafy.etf.updates;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/**
 * 해설 프롬프트와 금지 표현·법률 용어 예외 목록 (updates-content.md 6절). 코드 밖 리소스 파일({@code updates/*-<버전>.txt})에 두고 프롬프트
 * 버전을 붙인다. 목록이나 프롬프트를 바꾸면 버전을 올려 새 파일을 둔다.
 *
 * @param promptVersion {@code update_explanation.prompt_version}에 남기는 값
 * @param forbidden 금지 표현. 영문은 소문자로 둔다
 * @param legalTermExceptions 긴 낱말부터. 금지 표현 검사 전에 지운다
 */
public record UpdateExplanationRules(String promptVersion, String explainPrompt, String reviewPrompt,
	List<ForbiddenExpression> forbidden, List<String> legalTermExceptions) {

	private static final String COMMENT = "#";

	public UpdateExplanationRules {
		forbidden = List.copyOf(forbidden);
		legalTermExceptions = legalTermExceptions.stream().sorted(Comparator.comparingInt(String::length).reversed())
			.toList();
	}

	/**
	 * @param group 금지 표현 묶음(전망·인과·판정·권유·시장 평가)
	 */
	public record ForbiddenExpression(String group, String expression) {
	}

	/** 그 버전의 리소스 파일을 읽는다. 없으면 서버를 켤 때 바로 알도록 예외다 */
	public static UpdateExplanationRules load(String promptVersion) {
		List<ForbiddenExpression> forbidden = new ArrayList<>();
		for (String line : lines("forbidden-expressions", promptVersion)) {
			String[] parts = line.split("\t", 2);
			if (parts.length != 2 || parts[1].isBlank()) {
				throw new IllegalStateException("금지 표현 줄 형식이 '묶음<TAB>표현'이 아니다: version=" + promptVersion);
			}
			forbidden.add(new ForbiddenExpression(parts[0].strip(), parts[1].strip().toLowerCase(Locale.ROOT)));
		}
		return new UpdateExplanationRules(promptVersion, text("explain-prompt", promptVersion),
			text("review-prompt", promptVersion), forbidden, lines("legal-term-exceptions", promptVersion));
	}

	private static List<String> lines(String name, String version) {
		return text(name, version).lines().map(String::strip)
			.filter(line -> !line.isEmpty() && !line.startsWith(COMMENT)).toList();
	}

	private static String text(String name, String version) {
		String path = "updates/" + name + "-" + version + ".txt";
		try (InputStream in = UpdateExplanationRules.class.getClassLoader().getResourceAsStream(path)) {
			if (in == null) {
				throw new IllegalStateException("해설 리소스 파일이 없다: " + path);
			}
			return new String(in.readAllBytes(), StandardCharsets.UTF_8).strip();
		} catch (IOException e) {
			throw new UncheckedIOException("해설 리소스 파일을 읽지 못했다: " + path, e);
		}
	}
}
