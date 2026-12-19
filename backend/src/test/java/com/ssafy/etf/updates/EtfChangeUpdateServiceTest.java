package com.ssafy.etf.updates;

import static org.assertj.core.api.Assertions.*;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * 기초지수·이름 변경 판정 (UPD-07 보충 '받는 유형', Issue #350). 이름은 가짜 값이다.
 */
class EtfChangeUpdateServiceTest {

	@Test
	@DisplayName("일반 공백, NBSP, 전각 공백만 다른 값은 변경이 아니다")
	void ignoresUnicodeSpaces() {
		assertThat(EtfChangeUpdateService.changed("가짜 ETF", "가짜\u00A0ETF")).isFalse();
		assertThat(EtfChangeUpdateService.changed("가짜 ETF", "가짜\u3000ETF")).isFalse();
		assertThat(EtfChangeUpdateService.changed("가짜  ETF", " 가짜ETF\t")).isFalse();
	}

	@Test
	@DisplayName("글자나 대소문자가 다르면 변경이고, 한쪽이 없으면 변경이 아니다")
	void detectsTextChange() {
		assertThat(EtfChangeUpdateService.changed("KODEX 가짜", "Kodex 가짜")).isTrue();
		assertThat(EtfChangeUpdateService.changed("가짜 ETF", "새 ETF")).isTrue();
		assertThat(EtfChangeUpdateService.changed(null, "새 ETF")).isFalse();
	}
}
