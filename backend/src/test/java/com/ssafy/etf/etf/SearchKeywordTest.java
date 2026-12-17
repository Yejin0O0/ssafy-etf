package com.ssafy.etf.etf;

import static org.assertj.core.api.Assertions.*;

import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import com.ssafy.etf.global.exception.BusinessException;
import com.ssafy.etf.global.exception.CommonErrorCode;
import com.ssafy.etf.global.exception.FieldErrorResponse;

/**
 * 검색어 길이 검사와 정규화 (MVP-S01 보충, Issue #93).
 */
class SearchKeywordTest {

	@ParameterizedTest
	@ValueSource(strings = {"kodex200", "KODEX 200", "Kodex  200", "ＫＯＤＥＸ　２００", " kodex200\t"})
	@DisplayName("영문 대소문자·공백·전각 문자가 달라도 같은 검색어가 된다")
	void normalizesCaseWhiteSpaceAndFullWidth(String raw) {
		assertThat(SearchKeyword.from(raw)).map(SearchKeyword::value).contains("kodex200");
	}

	@Test
	@DisplayName("자모 분리형 한글도 완성형 종목명과 같은 검색어가 된다")
	void composesDecomposedHangul() {
		String decomposed = "각"; // 각(NFD)

		assertThat(SearchKeyword.from(decomposed)).map(SearchKeyword::value).contains("각");
	}

	@Test
	@DisplayName("특수문자는 지우지 않고 그대로 둔다")
	void keepsSpecialCharacters() {
		assertThat(SearchKeyword.from("S&P500")).map(SearchKeyword::value).contains("s&p500");
		assertThat(SearchKeyword.from("_")).map(SearchKeyword::value).contains("_");
	}

	@ParameterizedTest
	@ValueSource(strings = {"", " ", "　\t\n", " "})
	@DisplayName("공백만 있는 검색어는 검색어가 없는 것과 같다")
	void blankIsNoKeyword(String raw) {
		assertThat(SearchKeyword.from(raw)).isEmpty();
		assertThat(SearchKeyword.from(null)).isEmpty();
	}

	@Test
	@DisplayName("앞뒤 공백을 뺀 검색어가 코드 포인트로 50자면 처리한다")
	void acceptsFiftyCodePoints() {
		String emojis = "😀".repeat(50);

		assertThat(SearchKeyword.from("  " + emojis + "  ")).isPresent();
	}

	@Test
	@DisplayName("앞뒤 공백을 뺀 검색어가 51자면 자르지 않고 INVALID_INPUT(q, TOO_LONG)으로 거절한다")
	void rejectsFiftyOneCodePoints() {
		assertThatThrownBy(() -> SearchKeyword.from("a".repeat(51)))
			.isInstanceOfSatisfying(BusinessException.class, ex -> {
				assertThat(ex.getErrorCode()).isEqualTo(CommonErrorCode.INVALID_INPUT);
				assertThat(ex.getProperties()).containsEntry("errors",
					List.of(new FieldErrorResponse("q", "TOO_LONG", "검색어는 50자 이하여야 합니다.")));
			});
	}

	@Test
	@DisplayName("길이는 정규화 전에 센다. 가운데 공백도 글자 수에 들어간다")
	void countsLengthBeforeNormalizing() {
		assertThatThrownBy(() -> SearchKeyword.from("a ".repeat(25) + "a")).isInstanceOf(BusinessException.class);
	}

	@Test
	@DisplayName("종목명이 검색어와 같거나 종목코드가 검색어와 같으면 완전 일치다")
	void exactMatch() {
		SearchKeyword keyword = SearchKeyword.from("kodex 200").orElseThrow();

		assertThat(keyword.match("KODEX 200", "069500")).contains(SearchMatchType.EXACT);
		assertThat(SearchKeyword.from("069500").orElseThrow().match("KODEX 200", "069500"))
			.contains(SearchMatchType.EXACT);
	}

	@Test
	@DisplayName("종목명이 검색어로 시작하면 앞부분 일치다")
	void prefixMatch() {
		SearchKeyword keyword = SearchKeyword.from("kodex").orElseThrow();

		assertThat(keyword.match("KODEX 200", "069500")).contains(SearchMatchType.PREFIX);
	}

	@Test
	@DisplayName("종목명이나 종목코드 가운데에 검색어가 들어 있으면 포함이다. 종목코드 앞부분 일치도 포함이다")
	void containsMatch() {
		assertThat(SearchKeyword.from("200").orElseThrow().match("KODEX 200", "069500"))
			.contains(SearchMatchType.CONTAINS);
		assertThat(SearchKeyword.from("0695").orElseThrow().match("KODEX 200", "069500"))
			.contains(SearchMatchType.CONTAINS);
	}

	@Test
	@DisplayName("검색어가 없는 종목은 일치하지 않는다. _나 %는 글자 그대로만 맞는다")
	void noMatch() {
		assertThat(SearchKeyword.from("tiger").orElseThrow().match("KODEX 200", "069500")).isEmpty();
		assertThat(SearchKeyword.from("_").orElseThrow().match("KODEX 200", "069500")).isEmpty();
		assertThat(SearchKeyword.from("%").orElseThrow().match("KODEX 200", "069500")).isEmpty();
	}

	@ParameterizedTest
	@ValueSource(strings = {"ETF", "etf", " ＥＴＦ ", "ETF ETF"})
	@DisplayName("etf를 지우고 나면 비는 검색어는 검색어가 없는 것과 같다 (MVP-L10 보충)")
	void etfOnlyIsNoKeyword(String raw) {
		assertThat(SearchKeyword.from(raw)).isEmpty();
	}

	@Test
	@DisplayName("검색어와 종목명에서 etf를 모두 지우고 비교한다")
	void removesEtfFromKeywordAndName() {
		SearchKeyword keyword = SearchKeyword.from("KODEX 200 ETF").orElseThrow();

		assertThat(keyword.value()).isEqualTo("kodex200");
		assertThat(keyword.match("KODEX 200", "069500")).contains(SearchMatchType.EXACT);
		assertThat(SearchKeyword.from("반도체 ETF").orElseThrow().value()).isEqualTo("반도체");
		assertThat(SearchKeyword.from("kodex200").orElseThrow().match("KODEX 200 ETF", "069500"))
			.contains(SearchMatchType.EXACT);
	}

	@Test
	@DisplayName("자연어 검색에 보낼 원문은 앞뒤 공백만 뺀 입력 그대로다")
	void keepsOriginalText() {
		assertThat(SearchKeyword.from("  배당 많이 주는 반도체 ETF ").orElseThrow().original())
			.isEqualTo("배당 많이 주는 반도체 ETF");
	}
}
