package com.ssafy.etf.recommendation;

import static org.assertj.core.api.Assertions.*;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** 임베딩 입력 텍스트 (MVP-L09). 기초지수명 다음에 구성종목명을 순위대로 줄바꿈으로 잇는다. */
class EtfEmbeddingTextTest {

	@Test
	@DisplayName("기초지수명 다음에 구성종목명을 순위대로 줄바꿈으로 잇는다")
	void joinsIndexNameAndHoldingNamesByLine() {
		assertThat(EtfEmbeddingText.compose("더미 반도체 지수", List.of("더미전자", "더미반도체소재")))
			.hasValue("더미 반도체 지수\n더미전자\n더미반도체소재");
	}

	@Test
	@DisplayName("각 이름의 앞뒤 공백을 지우고, 비어 있는 이름은 뺀다")
	void trimsNamesAndDropsBlankNames() {
		assertThat(EtfEmbeddingText.compose("  더미 반도체 지수 ", Arrays.asList(" 더미전자 ", "", null, "  ", "더미화학")))
			.hasValue("더미 반도체 지수\n더미전자\n더미화학");
	}

	@Test
	@DisplayName("구성종목명은 앞에서부터 최대 10개만 쓴다. 빈 이름은 개수에 넣지 않는다")
	void usesAtMostTenHoldingNames() {
		List<String> names = new ArrayList<>();
		names.add(" ");
		for (int i = 1; i <= 12; i++) {
			names.add("더미종목" + i);
		}

		String text = EtfEmbeddingText.compose("더미 지수", names).orElseThrow();

		assertThat(text.split("\n")).hasSize(11).endsWith("더미종목10");
	}

	@Test
	@DisplayName("기초지수명이 없으면 구성종목명만으로 만든다")
	void usesHoldingNamesOnlyWithoutIndexName() {
		assertThat(EtfEmbeddingText.compose(" ", List.of("더미전자"))).hasValue("더미전자");
		assertThat(EtfEmbeddingText.compose(null, List.of("더미전자"))).hasValue("더미전자");
	}

	@Test
	@DisplayName("구성종목명이 하나도 없으면 입력 누락이다. 기초지수명만 있어도 만들지 않는다")
	void isMissingWithoutHoldingNames() {
		assertThat(EtfEmbeddingText.compose("더미 지수", List.of())).isEmpty();
		assertThat(EtfEmbeddingText.compose("더미 지수", Arrays.asList(" ", null))).isEmpty();
	}

	@Test
	@DisplayName("해시는 입력 텍스트의 SHA-256 hex다")
	void hashIsSha256Hex() {
		assertThat(EtfEmbeddingText.hash("abc"))
			.isEqualTo("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad");
	}
}
