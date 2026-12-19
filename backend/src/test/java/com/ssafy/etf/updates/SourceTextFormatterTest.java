package com.ssafy.etf.updates;

import static org.assertj.core.api.Assertions.*;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * 원문 발췌 형식 (data-pipeline.md 'ETF 소식 수집', Issue #346). 원문은 가짜 값이다.
 */
class SourceTextFormatterTest {

	@Test
	@DisplayName("숫자 엔터티는 10진·16진 모두 풀고, 문자로 쓸 수 없는 번호는 그대로 둔다(예외로 수집을 멈추지 않는다)")
	void numericEntities() {
		assertThat(SourceTextFormatter.toText("<p>&#65;&#xAC00;&#X41;</p>")).isEqualTo("A가A");
		assertThat(SourceTextFormatter.toText("<p>&#x110000; &#55296; &#99999999999;</p>"))
			.isEqualTo("&#x110000; &#55296; &#99999999999;");
	}

	@Test
	@DisplayName("표의 행은 줄로, 셀은 ' | '로 잇는다. 빈 셀은 '-'로 자리를 지키고 행 끝의 빈 셀만 뺀다")
	void tableCells() {
		assertThat(SourceTextFormatter.toText("<table><tr><td>항목</td><td>당기</td><td>전기</td></tr>"
			+ "<tr><td>매출</td><td></td><td>100</td></tr><tr><td></td><td>x</td><td></td></tr></table>"))
			.isEqualTo("항목 | 당기 | 전기\n매출 | - | 100\n- | x");
	}

	@Test
	@DisplayName("셀 안의 문단과 줄바꿈은 행을 나누지 않는다")
	void paragraphsInsideCell() {
		assertThat(SourceTextFormatter.toText("<table><tr><td><p>매출</p></td><td><p>100</p><br/>억원</td>"
			+ "<td><p>90</p></td></tr></table>")).isEqualTo("매출 | 100 억원 | 90");
	}
}
