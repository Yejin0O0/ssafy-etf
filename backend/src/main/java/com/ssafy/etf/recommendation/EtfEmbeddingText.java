package com.ssafy.etf.recommendation;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * 임베딩 입력 텍스트 (MVP-L09). 같은 텍스트를 해시 계산과 임베딩 생성에 함께 쓴다. 수치(비중·가격 등)는 넣지 않는다 (ADR 0024).
 */
public final class EtfEmbeddingText {

	/** 임베딩에 쓰는 구성종목명 최대 개수 */
	static final int MAX_HOLDINGS = 10;

	private EtfEmbeddingText() {
		// 인스턴스를 만들지 않는다
	}

	/**
	 * 기초지수명 다음에 구성종목명을 받은 순서대로 놓고 줄바꿈으로 잇는다. 이름은 앞뒤 공백을 지우고, 빈 이름은 뺀다.
	 *
	 * @param indexName 기초지수명. 없으면 구성종목명만으로 만든다
	 * @param holdingNames 현금·파생 행을 뺀 구성종목명. 순위 순
	 * @return 구성종목명이 하나도 없으면 빈 값(입력 누락)
	 */
	public static Optional<String> compose(String indexName, List<String> holdingNames) {
		List<String> holdings = holdingNames.stream()
			.filter(Objects::nonNull)
			.map(String::strip)
			.filter(name -> !name.isEmpty())
			.limit(MAX_HOLDINGS)
			.toList();
		if (holdings.isEmpty()) {
			return Optional.empty();
		}
		List<String> lines = new ArrayList<>();
		if (indexName != null && !indexName.isBlank()) {
			lines.add(indexName.strip());
		}
		lines.addAll(holdings);
		return Optional.of(String.join("\n", lines));
	}

	/** 입력 텍스트의 SHA-256 hex. 텍스트가 바뀌었는지 확인할 때 쓴다 */
	public static String hash(String text) {
		try {
			byte[] digest = MessageDigest.getInstance("SHA-256").digest(text.getBytes(StandardCharsets.UTF_8));
			return HexFormat.of().formatHex(digest);
		} catch (NoSuchAlgorithmException ex) {
			throw new IllegalStateException("SHA-256을 쓸 수 없다", ex);
		}
	}
}
