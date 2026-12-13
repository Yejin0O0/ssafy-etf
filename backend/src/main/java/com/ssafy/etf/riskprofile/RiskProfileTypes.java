package com.ssafy.etf.riskprofile;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.Map;
import java.util.Optional;

import tools.jackson.databind.json.JsonMapper;

/**
 * 유형 코드별 이름·한마디와 링크 미리보기 이미지 (MVP-T09). 원본은 {@code docs/design/risk-profile-content.md} 3절이고
 * {@code riskprofile/profile-types.json}은 그 표를 옮긴 것이다. FE {@code profileTypeContent.ts}와 함께 맞춘다.
 *
 * @param types 유형 코드(예: S-M-I) → 이름·한마디와 이미지
 */
public record RiskProfileTypes(Map<String, Type> types) {

	private static final String RESOURCE = "/riskprofile/profile-types.json";

	public RiskProfileTypes {
		types = Map.copyOf(types);
	}

	/** 클래스패스의 JSON 리소스를 읽는다 */
	public static RiskProfileTypes load() {
		try (InputStream input = RiskProfileTypes.class.getResourceAsStream(RESOURCE)) {
			if (input == null) {
				throw new IllegalStateException("투자성향 유형 리소스가 없다: " + RESOURCE);
			}
			return JsonMapper.builder().build().readValue(input, RiskProfileTypes.class);
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
	}

	/** 모르는 유형 코드면 비어 있다 */
	public Optional<Type> find(String code) {
		return Optional.ofNullable(code).map(types::get);
	}

	/**
	 * @param name 유형 이름
	 * @param tagline 유형 한마디. 링크 미리보기 설명(og:description)에 쓴다. 아직 정해지지 않았으면 null
	 * @param ogImage FE가 내주는 미리보기 이미지 경로(예: /og/S-M-I.png). 아직 없으면 null이고 기본 이미지를 쓴다
	 */
	public record Type(String name, String tagline, String ogImage) {
	}
}
