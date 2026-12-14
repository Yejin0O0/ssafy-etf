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

		@ParameterizedTest(name = "{0}")
		@CsvSource({"가짜 AI전력", "가짜 글로벌AI", "가짜 Global AI Index", "가짜 생성형AI액티브", "가짜 (AI)"})
		@DisplayName("영문 포함어 앞뒤에 영문자가 없으면 AI·기술이 붙는다")
		void englishKeywordAsWord(String name) {
			assertThat(classifyNamed(name, null).themes()).containsExactly("AI·기술");
		}

		@ParameterizedTest(name = "{0}")
		@CsvSource({"가짜 MSCI Taiwan", "가짜 S&P 500 Daily", "가짜 Thailand", "가짜 China Mainland"})
		@DisplayName("영문 단어 안에 든 ai는 포함어로 보지 않는다")
		void englishKeywordInsideWordIsIgnored(String indexName) {
			assertThat(classifyNamed("가짜 ETF", indexName).themes()).isEmpty();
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
	@DisplayName("시장대표 여부")
	class MarketRepresentativeRule {

		private Boolean isMarketRepresentative(String name, String assetPath, String themeCode,
			BigDecimal yieldMultiple) {
			return EtfClassifier.classify(
				new EtfClassificationSource(name, null, assetPath, "국내", themeCode, yieldMultiple))
				.isMarketRepresentative();
		}

		@Test
		@DisplayName("asset_path 둘째 칸이 시장대표이고 배수 1이면 시장대표다(KODEX 200과 같은 원본값)")
		void marketRepresentativePathWithSingleMultiple() {
			assertThat(isMarketRepresentative("가짜 200", MARKET_REPRESENTATIVE_PATH, "0101999", new BigDecimal("1.0")))
				.isTrue();
		}

		@Test
		@DisplayName("업종섹터 경로는 theme_code가 종합주식(0101999)이어도 시장대표가 아니다(KODEX 반도체와 같은 원본값)")
		void sectorPathIsNotMarketRepresentative() {
			assertThat(isMarketRepresentative("가짜 반도체", "주식 > 업종섹터 > 업종테마", "0101999", BigDecimal.ONE))
				.isFalse();
		}

		@ParameterizedTest(name = "배수 {0}")
		@CsvSource({"2", "-1", "-2"})
		@DisplayName("시장대표 경로라도 배수가 1이 아니면 시장대표가 아니다(KODEX 레버리지·인버스와 같은 원본값)")
		void leveragedIsNotMarketRepresentative(BigDecimal yieldMultiple) {
			assertThat(isMarketRepresentative("가짜 레버리지", MARKET_REPRESENTATIVE_PATH, "0301002", yieldMultiple))
				.isFalse();
		}

		@Test
		@DisplayName("상품명에 커버드콜이 있으면 시장대표가 아니다")
		void coveredCallIsNotMarketRepresentative() {
			assertThat(isMarketRepresentative("가짜 미국배당커버드콜액티브", MARKET_REPRESENTATIVE_PATH, "0101999",
				BigDecimal.ONE)).isFalse();
		}
	}

	@Nested
	@DisplayName("단기 자금용")
	class ShortTermCashRule {

		private EtfClassification classifyCash(String assetPath, String themeCode) {
			return EtfClassifier.classify(
				new EtfClassificationSource("가짜 ETF", null, assetPath, "국내", themeCode, BigDecimal.ONE));
		}

		@ParameterizedTest(name = "theme_code {0}")
		@CsvSource({"0108001", "0108002", "0108003", "0102004"})
		@DisplayName("theme_code가 단기금리·MMF·초단기채권·단기채면 단기 자금용이다")
		void shortTermThemeCode(String themeCode) {
			assertThat(classifyCash("채권 > 국공채 > 중기", themeCode).isShortTermCash()).isTrue();
		}

		@ParameterizedTest(name = "{0}")
		@CsvSource({"채권 > 국공채 > 단기", "채권 > 혼합 > 단기"})
		@DisplayName("asset_path가 단기 채권 경로면 단기 자금용이다(KODEX 단기채권과 같은 원본값)")
		void shortTermBondPath(String assetPath) {
			assertThat(classifyCash(assetPath, "0102001").isShortTermCash()).isTrue();
		}

		@Test
		@DisplayName("CD금리 ETF는 단기 자금용이고 자산 유형은 기타다(TIGER CD금리투자KIS와 같은 원본값)")
		void cdRateIsShortTermCashAndOther() {
			EtfClassification classification = classifyCash("기타 > 기타", "0108001");
			assertThat(classification.isShortTermCash()).isTrue();
			assertThat(classification.assetClass()).isEqualTo(AssetClass.OTHER);
		}

		@Test
		@DisplayName("단기 theme_code도 단기 경로도 아니면 단기 자금용이 아니다")
		void notShortTermCash() {
			assertThat(classifyCash("채권 > 국공채 > 장기", "0102001").isShortTermCash()).isFalse();
			assertThat(classifyCash(MARKET_REPRESENTATIVE_PATH, "0101999").isShortTermCash()).isFalse();
		}
	}

	@Nested
	@DisplayName("결측 처리")
	class MissingSourceRule {

		@Test
		@DisplayName("ETFro 원본이 아예 없으면 자산 유형·투자 지역·시장대표 여부·단기 자금용이 모두 미확인(null)이다")
		void noEtfroDataIsUnknown() {
			EtfClassification classification = EtfClassifier.classify(
				new EtfClassificationSource("가짜 ETF", null, null, null, null, null));

			assertThat(classification.assetClass()).isNull();
			assertThat(classification.region()).isNull();
			assertThat(classification.isMarketRepresentative()).isNull();
			assertThat(classification.isShortTermCash()).isNull();
			assertThat(classification.themes()).isEmpty();
		}

		@Test
		@DisplayName("빈 문자열도 원본이 없는 것으로 보고 기타로 채우지 않는다")
		void blankIsUnknown() {
			EtfClassification classification = EtfClassifier.classify(
				new EtfClassificationSource("가짜 ETF", "", " ", "", "", BigDecimal.ONE));

			assertThat(classification.assetClass()).isNull();
			assertThat(classification.region()).isNull();
			assertThat(classification.isMarketRepresentative()).isNull();
			assertThat(classification.isShortTermCash()).isNull();
		}

		@Test
		@DisplayName("asset_path 첫 칸이 비어 있으면 기타가 아니라 미확인(null)이다")
		void emptyFirstSegmentIsUnknown() {
			assertThat(classify(" > 시장대표", "국내").assetClass()).isNull();
		}

		@Test
		@DisplayName("배수가 없으면 시장대표 경로라도 시장대표 여부는 미확인(null)이다")
		void missingYieldMultipleIsUnknown() {
			assertThat(EtfClassifier.classify(new EtfClassificationSource("가짜 200", null,
				MARKET_REPRESENTATIVE_PATH, "국내", "0101999", null)).isMarketRepresentative()).isNull();
		}

		@Test
		@DisplayName("단기 자금용은 있는 값만으로 참이면 참이고, 참이 아닌데 원본 하나가 없으면 미확인(null)이다")
		void shortTermCashWithPartialSource() {
			assertThat(EtfClassifier.classify(new EtfClassificationSource("가짜 CD금리", null, null, "국내", "0108001",
				BigDecimal.ONE)).isShortTermCash()).isTrue();
			assertThat(EtfClassifier.classify(new EtfClassificationSource("가짜 단기채권", null, "채권 > 국공채 > 단기",
				"국내", null, BigDecimal.ONE)).isShortTermCash()).isTrue();
			assertThat(EtfClassifier.classify(new EtfClassificationSource("가짜 ETF", null, null, "국내", "0101999",
				BigDecimal.ONE)).isShortTermCash()).isNull();
			assertThat(EtfClassifier.classify(new EtfClassificationSource("가짜 ETF", null, MARKET_REPRESENTATIVE_PATH,
				"국내", null, BigDecimal.ONE)).isShortTermCash()).isNull();
		}

		@Test
		@DisplayName("기초지수명이 없어도 상품명으로 테마를 판정하고, 걸리지 않으면 빈 배열이다")
		void themesWithoutIndexName() {
			assertThat(EtfClassifier.classify(new EtfClassificationSource("가짜 2차전지", null, null, null, null,
				null)).themes()).containsExactly("2차전지");
			assertThat(EtfClassifier.classify(new EtfClassificationSource("가짜 200", null, MARKET_REPRESENTATIVE_PATH,
				"국내", "0101999", BigDecimal.ONE)).themes()).isEmpty();
		}

		@Test
		@DisplayName("원본이 있는데 규칙에 걸리지 않을 때만 기타·빈 배열·거짓이 된다")
		void confirmedNegativeValues() {
			EtfClassification classification = EtfClassifier.classify(new EtfClassificationSource("가짜 리츠", null,
				"부동산 > 리츠", "국내", "0105001", BigDecimal.ONE));

			assertThat(classification.themes()).isEmpty();
			assertThat(classification.isMarketRepresentative()).isFalse();
			assertThat(classification.isShortTermCash()).isFalse();
		}

		@Test
		@DisplayName("상품명은 배치 검증상 항상 있으므로 없으면 받지 않는다")
		void nameIsRequired() {
			assertThatNullPointerException().isThrownBy(
				() -> new EtfClassificationSource(null, null, null, null, null, null));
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

	@Nested
	@DisplayName("환헤지 여부")
	class CurrencyHedgedRule {

		private Boolean hedged(String name, String assetPath, String marketPath) {
			return EtfClassifier.classify(
				new EtfClassificationSource(name, null, assetPath, marketPath, "0101999", BigDecimal.ONE))
				.currencyHedged();
		}

		@ParameterizedTest(name = "{0}")
		@CsvSource({"가짜 미국나스닥100(H)", "가짜 미국S&P500(합성 H)"})
		@DisplayName("해외 ETF는 상품명에 (H)·(합성 H)가 있으면 환헤지다")
		void overseasWithHedgeMarkIsHedged(String name) {
			assertThat(hedged(name, MARKET_REPRESENTATIVE_PATH, "해외 > 북미 > 미국")).isTrue();
		}

		@Test
		@DisplayName("해외 ETF는 상품명에 (H)가 없으면 환노출이다")
		void overseasWithoutHedgeMarkIsNotHedged() {
			assertThat(hedged("가짜 차이나항셍", MARKET_REPRESENTATIVE_PATH, "해외 > 아시아 > 중국")).isFalse();
		}

		@ParameterizedTest(name = "{0}")
		@CsvSource({"가짜 미국지수엔화노출(H)", "가짜 미국지수엔화노출(합성 H)"})
		@DisplayName("해외 ETF는 상품명에 '노출'이 있으면 (H)·(합성 H)가 있어도 환노출이다")
		void overseasExposureNameIsNotHedgedEvenWithHedgeMark(String name) {
			assertThat(hedged(name, MARKET_REPRESENTATIVE_PATH, "해외 > 북미 > 미국")).isFalse();
		}

		@Test
		@DisplayName("국내 ETF는 상품명에 '노출'이 있어도 해당 없음(null)이다")
		void domesticExposureNameIsNotApplicable() {
			assertThat(hedged("가짜 국내엔화노출(H)", MARKET_REPRESENTATIVE_PATH, "국내")).isNull();
		}

		@Test
		@DisplayName("국내 ETF는 상품명에 (H)가 있어도 해당 없음(null)이다")
		void domesticIsNotApplicable() {
			assertThat(hedged("가짜 국내(H)", MARKET_REPRESENTATIVE_PATH, "국내")).isNull();
		}

		@Test
		@DisplayName("투자 지역이 미확인이면 환헤지 여부도 미확인(null)이다")
		void unknownRegionIsUnknown() {
			assertThat(hedged("가짜 미국(H)", MARKET_REPRESENTATIVE_PATH, null)).isNull();
		}

		@Test
		@DisplayName("자산 유형이 주식이 아니어도 투자 지역으로 판정한다")
		void judgedByRegionRegardlessOfAssetClass() {
			assertThat(hedged("가짜 미국채10년선물(H)", "채권 > 국공채 > 장기", "해외 > 북미 > 미국")).isTrue();
		}
	}
}
