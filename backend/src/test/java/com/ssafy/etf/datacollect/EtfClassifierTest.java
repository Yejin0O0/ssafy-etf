package com.ssafy.etf.datacollect;

import static org.assertj.core.api.Assertions.*;

import java.math.BigDecimal;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/**
 * ETF 분류 규칙 (Issue #98, {@code docs/data/classification.md}). 실제 종목명 대신 같은 원본값을 가진 가짜 입력을 쓴다.
 */
class EtfClassifierTest {

	private static final String MARKET_REPRESENTATIVE_PATH = "주식 > 시장대표 > 시장대표";

	private static EtfClassification classify(String assetPath, String marketPath) {
		return EtfClassifier.classify(
			new EtfClassificationSource("가짜 ETF", null, assetPath, marketPath, "0101999", BigDecimal.ONE));
	}

	@Nested
	@DisplayName("자산 유형")
	class AssetClassRule {

		@ParameterizedTest(name = "{0} → {1}")
		@CsvSource({
			"주식 > 시장대표 > 시장대표, STOCK",
			"채권 > 국공채 > 단기, BOND",
			"원자재 > 금, COMMODITY",
			"부동산 > 리츠, REAL_ESTATE",
			"통화 > 달러, CURRENCY",
			"기타 > 기타, OTHER",
			"혼합자산 > 주식혼합, MIXED"})
		@DisplayName("asset_path 첫 칸으로 자산 유형을 정하고, ETFro 값 '혼합자산'은 혼합이 된다")
		void assetClassFromFirstPathSegment(String assetPath, AssetClass expected) {
			assertThat(classify(assetPath, "국내").assetClass()).isEqualTo(expected);
		}

		@Test
		@DisplayName("asset_path가 '주식' 한 칸뿐이어도 주식이다")
		void singleSegmentPath() {
			assertThat(classify("주식", "국내").assetClass()).isEqualTo(AssetClass.STOCK);
		}

		@Test
		@DisplayName("자산 유형 목록에 없는 첫 칸은 기타가 된다")
		void unknownFirstSegmentIsOther() {
			assertThat(classify("가상자산 > 비트코인", "국내").assetClass()).isEqualTo(AssetClass.OTHER);
		}
	}

	@Nested
	@DisplayName("테마")
	class ThemeRule {

		private EtfClassification classifyNamed(String name, String indexName) {
			return EtfClassifier.classify(new EtfClassificationSource(name, indexName, MARKET_REPRESENTATIVE_PATH,
				"국내", "0101999", BigDecimal.ONE));
		}

		@Test
		@DisplayName("상품명에 테마 키워드 사전 포함어가 있으면 그 테마가 붙는다")
		void themeFromName() {
			assertThat(classifyNamed("가짜 반도체", null).themes()).containsExactly("반도체");
			assertThat(classifyNamed("가짜 전고체 액티브", null).themes()).containsExactly("2차전지");
			assertThat(classifyNamed("가짜 미국빅테크", null).themes()).containsExactly("AI·기술");
		}

		@Test
		@DisplayName("기초지수명에만 포함어가 있어도 테마가 붙는다")
		void themeFromIndexName() {
			assertThat(classifyNamed("가짜 ETF", "가짜 필라델피아 지수").themes()).containsExactly("반도체");
		}

		@Test
		@DisplayName("영문 포함어는 대소문자를 구분하지 않는다")
		void englishKeywordIgnoresCase() {
			assertThat(classifyNamed("가짜 Ai전력", null).themes()).containsExactly("AI·기술");
			assertThat(classifyNamed("가짜 dram", null).themes()).containsExactly("반도체");
		}

		@Test
		@DisplayName("포함어가 여러 테마에 걸리면 테마가 여러 개 붙는다")
		void multipleThemes() {
			assertThat(classifyNamed("가짜 AI반도체", "가짜 2차전지 지수").themes())
				.containsExactly("반도체", "AI·기술", "2차전지");
		}

		@Test
		@DisplayName("테마 값에 관심 분야 선택지(반도체 / AI·기술 / 2차전지)가 글자까지 같게 들어 있다")
		void themeLabelsMatchInterestTopics() {
			assertThat(Theme.labels()).contains("반도체", "AI·기술", "2차전지");
		}
	}

	@Nested
	@DisplayName("투자 지역")
	class RegionRule {

		@ParameterizedTest(name = "{0} → {1}")
		@CsvSource({
			"국내, DOMESTIC",
			"국내 > 코스피, DOMESTIC",
			"해외 > 북미 > 미국, US",
			"해외 > 아시아 > 중국, OTHER_OVERSEAS",
			"해외 > 글로벌, OTHER_OVERSEAS"})
		@DisplayName("market_path가 국내로 시작하면 국내, 미국이 들어 있으면 미국, 나머지 해외는 기타 해외다")
		void regionFromMarketPath(String marketPath, Region expected) {
			assertThat(classify(MARKET_REPRESENTATIVE_PATH, marketPath).region()).isEqualTo(expected);
		}
	}
}
