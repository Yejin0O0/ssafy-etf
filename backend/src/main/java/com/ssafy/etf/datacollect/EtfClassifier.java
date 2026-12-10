package com.ssafy.etf.datacollect;

import java.math.BigDecimal;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Stream;

import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;

/**
 * ETFro 원본 필드와 상품명·기초지수명으로 분류 값을 계산한다(MVP-D02·L03·L06). 규칙의 원본은 {@code docs/data/classification.md}다.
 * 판정할 원본이 없으면 {@code null}(미확인)로 두고, '기타'·빈 배열·거짓은 원본으로 확인된 경우에만 쓴다.
 */
public final class EtfClassifier {

	private static final String PATH_DELIMITER = ">";

	/** 참·거짓 판정값의 null은 오류가 아니라 '미확인'이라는 값이다(classification.md 결측 처리) */
	private static final String NULL_IS_UNKNOWN = "null은 판정할 원본이 없다는 미확인 값이다";

	/** {@code asset_path} 둘째 칸이 이 값이면 시장대표 후보다 */
	private static final String MARKET_REPRESENTATIVE = "시장대표";

	/** 상품명에 이 말이 있으면 시장대표 경로라도 시장대표가 아니다 */
	private static final String COVERED_CALL = "커버드콜";

	/** 단기금리(CD금리·KOFR 등)·MMF·초단기채권·단기채 */
	private static final Set<String> SHORT_TERM_THEME_CODES = Set.of("0108001", "0108002", "0108003", "0102004");

	private static final Set<List<String>> SHORT_TERM_ASSET_PATHS = Set.of(
		List.of("채권", "국공채", "단기"),
		List.of("채권", "혼합", "단기"));

	private EtfClassifier() {
		// 인스턴스를 만들지 않는다
	}

	public static EtfClassification classify(EtfClassificationSource source) {
		List<String> assetPath = splitPath(source.assetPath());
		String marketPath = blankToNull(source.marketPath());
		return new EtfClassification(
			assetPath == null ? null : AssetClass.fromAssetPathHead(assetPath.getFirst()),
			marketPath == null ? null : Region.fromMarketPath(marketPath),
			Theme.match(Stream.of(source.name(), source.indexName()).filter(Objects::nonNull).toList()),
			isMarketRepresentative(source.name(), assetPath, source.yieldMultiple()),
			isShortTermCash(assetPath, blankToNull(source.themeCode())));
	}

	/**
	 * {@code asset_path} 둘째 칸이 '시장대표'이고 배수가 1이며 상품명에 '커버드콜'이 없으면 참. {@code asset_path}나 배수가 없으면
	 * {@code null}이다. {@code theme_code} 0101999(종합주식)는 업종 ETF도 포함하므로 쓰지 않는다.
	 */
	@SuppressFBWarnings(value = "NP_BOOLEAN_RETURN_NULL", justification = NULL_IS_UNKNOWN)
	private static Boolean isMarketRepresentative(String name, List<String> assetPath, BigDecimal yieldMultiple) {
		if (assetPath == null || yieldMultiple == null) {
			return null;
		}
		return assetPath.size() > 1
			&& MARKET_REPRESENTATIVE.equals(assetPath.get(1))
			&& yieldMultiple.compareTo(BigDecimal.ONE) == 0
			&& !name.contains(COVERED_CALL);
	}

	/**
	 * 단기 {@code theme_code}이거나 단기 채권 경로면 참. 있는 값만으로 참이 아닌데 {@code theme_code}나 {@code asset_path}가 없으면
	 * {@code null}이다.
	 */
	@SuppressFBWarnings(value = "NP_BOOLEAN_RETURN_NULL", justification = NULL_IS_UNKNOWN)
	private static Boolean isShortTermCash(List<String> assetPath, String themeCode) {
		if (themeCode != null && SHORT_TERM_THEME_CODES.contains(themeCode)) {
			return true;
		}
		if (assetPath != null && SHORT_TERM_ASSET_PATHS.contains(assetPath)) {
			return true;
		}
		if (themeCode == null || assetPath == null) {
			return null;
		}
		return false;
	}

	/** {@code 주식 > 시장대표 > 시장대표}를 칸 목록으로 나눈다. 값이 없거나 첫 칸이 비면 {@code null} */
	private static List<String> splitPath(String path) {
		String value = blankToNull(path);
		if (value == null) {
			return null;
		}
		List<String> segments = Arrays.stream(value.split(PATH_DELIMITER)).map(String::strip).toList();
		if (segments.isEmpty() || segments.getFirst().isEmpty()) {
			return null;
		}
		return segments;
	}

	private static String blankToNull(String value) {
		if (value == null || value.isBlank()) {
			return null;
		}
		return value.strip();
	}
}
