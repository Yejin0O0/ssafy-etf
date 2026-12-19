package com.ssafy.etf.updates;

import static org.assertj.core.api.Assertions.*;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * 해설 입력 전처리 (UPD-06 보충, Issue #348). 원문은 가짜 값이다.
 */
class SourceTablePreprocessorTest {

	@Test
	@DisplayName("표의 행은 첫 칸을 항목으로 한 '항목: 값' 줄로 바꾸고, 빈 셀 '-'는 그대로 남긴다")
	void convertsTableRowsToItemValueLines() {
		String excerpt = "1. 신주의 종류와 수\n보통주식 (주) | -\n기타주식 (주) | 2,760,691\n구분 | 당기 | 전기\n매출 | - | 100";

		assertThat(SourceTablePreprocessor.toLlmInput(excerpt)).isEqualTo(
			"1. 신주의 종류와 수\n보통주식 (주): -\n기타주식 (주): 2,760,691\n구분: 당기 | 전기\n매출: - | 100");
	}

	@Test
	@DisplayName("표가 아닌 줄은 바꾸지 않는다")
	void keepsPlainLines() {
		assertThat(SourceTablePreprocessor.toLlmInput("가나다 라마\nABC")).isEqualTo("가나다 라마\nABC");
	}
}
