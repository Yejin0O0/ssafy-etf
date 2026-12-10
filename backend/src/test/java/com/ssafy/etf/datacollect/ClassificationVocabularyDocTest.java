package com.ssafy.etf.datacollect;

import static org.assertj.core.api.Assertions.*;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * 태그 어휘 목록과 화면 표기가 {@code docs/data/classification.md}로 관리되고, 코드의 값과 같은지 확인한다 (Issue #98). 테스트는
 * {@code backend/}에서 돌므로 레포 루트의 문서를 상대 경로로 읽는다.
 */
class ClassificationVocabularyDocTest {

	private static final Path DOC = Path.of("..", "docs", "data", "classification.md");

	@Test
	@DisplayName("태그 어휘 표에 자산 유형·투자 지역·테마의 코드·값·화면 표기가 코드와 같게 적혀 있다")
	void vocabularyTableMatchesCode() throws IOException {
		List<List<String>> expected = new java.util.ArrayList<>();
		Arrays.stream(AssetClass.values())
			.forEach(value -> expected.add(List.of("`asset_class`", "`" + value.name() + "`", value.getLabel())));
		Arrays.stream(Region.values())
			.forEach(value -> expected.add(List.of("`region`", "`" + value.name() + "`", value.getLabel())));
		Theme.labels().forEach(label -> expected.add(List.of("`themes`", "-", label)));

		List<List<String>> documented = tableRows("## 태그 어휘와 화면 표기").stream()
			.map(row -> row.subList(0, 3))
			.toList();

		assertThat(documented).containsExactlyElementsOf(expected);
		assertThat(tableRows("## 태그 어휘와 화면 표기")).allSatisfy(row -> assertThat(row.get(3)).isNotBlank());
	}

	@Test
	@DisplayName("테마의 화면 표기는 관심 분야 선택지와 같아야 하므로 테마 이름과 글자까지 같다")
	void themeDisplayLabelEqualsThemeName() throws IOException {
		List<List<String>> themeRows = tableRows("## 태그 어휘와 화면 표기").stream()
			.filter(row -> row.get(0).equals("`themes`"))
			.toList();

		assertThat(themeRows).extracting(row -> row.get(3)).containsExactlyElementsOf(Theme.labels());
	}

	@Test
	@DisplayName("테마 키워드 사전 표의 테마와 포함어가 코드의 사전과 같다")
	void themeDictionaryMatchesCode() throws IOException {
		Map<String, List<String>> documented = tableRows("## 테마 키워드 사전").stream()
			.collect(Collectors.toMap(row -> row.get(0),
				row -> Arrays.stream(row.get(1).split(",")).map(String::strip).toList(),
				(first, second) -> first, java.util.LinkedHashMap::new));

		Map<String, List<String>> code = Arrays.stream(Theme.values())
			.collect(Collectors.toMap(Theme::getLabel, Theme::getKeywords,
				(first, second) -> first, java.util.LinkedHashMap::new));

		assertThat(documented).containsExactlyEntriesOf(code);
	}

	/** 제목 아래 첫 표의 본문 행(머리글·구분선 제외)을 칸 목록으로 돌려준다. */
	private static List<List<String>> tableRows(String heading) throws IOException {
		List<String> lines = Files.readAllLines(DOC, StandardCharsets.UTF_8);
		int start = lines.indexOf(heading);
		assertThat(start).as("%s 절이 문서에 있다", heading).isNotNegative();

		List<String> table = lines.subList(start + 1, lines.size()).stream()
			.dropWhile(line -> !line.startsWith("|"))
			.takeWhile(line -> line.startsWith("|"))
			.toList();
		return table.stream()
			.skip(2)
			.map(String::strip)
			.map(line -> Arrays.stream(line.substring(1, line.length() - 1).split("\\|")).map(String::strip).toList())
			.toList();
	}
}
