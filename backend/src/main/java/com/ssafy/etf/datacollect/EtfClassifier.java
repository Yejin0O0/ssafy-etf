package com.ssafy.etf.datacollect;

import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import java.util.stream.Stream;

/**
 * ETFro 원본 필드와 상품명·기초지수명으로 분류 값을 계산한다(MVP-D02·L03·L06). 규칙의 원본은 {@code docs/data/classification.md}다.
 * 판정할 원본이 없으면 {@code null}(미확인)로 두고, '기타'·빈 배열·거짓은 원본으로 확인된 경우에만 쓴다.
 */
public final class EtfClassifier {

	private static final String PATH_DELIMITER = ">";

	private EtfClassifier() {}

	public static EtfClassification classify(EtfClassificationSource source) {
		List<String> assetPath = splitPath(source.assetPath());
		String marketPath = blankToNull(source.marketPath());
		return new EtfClassification(
			assetPath == null ? null : AssetClass.fromAssetPathHead(assetPath.getFirst()),
			marketPath == null ? null : Region.fromMarketPath(marketPath),
			Theme.match(Stream.of(source.name(), source.indexName()).filter(Objects::nonNull).toList()),
			null,
			null);
	}

	/** {@code 주식 > 시장대표 > 시장대표}를 칸 목록으로 나눈다. 값이 없으면 {@code null} */
	private static List<String> splitPath(String path) {
		String value = blankToNull(path);
		if (value == null) {
			return null;
		}
		return Arrays.stream(value.split(PATH_DELIMITER)).map(String::strip).toList();
	}

	private static String blankToNull(String value) {
		if (value == null || value.isBlank()) {
			return null;
		}
		return value.strip();
	}
}
