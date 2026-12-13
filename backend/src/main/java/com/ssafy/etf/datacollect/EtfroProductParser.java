package com.ssafy.etf.datacollect;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.List;

import tools.jackson.databind.JsonNode;

/**
 * ETFro 종목 응답({@code /etf/{코드}.json})에서 기본 속성과 분류 원본을 읽는다. 원본의 키 없음·{@code null}·빈 문자열, 날짜가 아닌 날짜 값,
 * 숫자가 아닌 숫자 값은 {@code null}로 읽고, 숫자 0은 0으로 읽는다(field-mapping.md 공통 결측 규칙).
 */
public final class EtfroProductParser {

	/** 날짜는 {@code 20261118}(숫자·문자)과 {@code 2026-11-18}을 읽는다 */
	private static final List<DateTimeFormatter> DATE_FORMATS = List.of(DateTimeFormatter.BASIC_ISO_DATE,
		DateTimeFormatter.ISO_LOCAL_DATE);

	private EtfroProductParser() {
		// 인스턴스를 만들지 않는다
	}

	public static EtfroProduct parse(JsonNode response) {
		JsonNode classification = response.path("classification");
		JsonNode returns = response.path("returns_pct");
		return new EtfroProduct(
			text(response.path("isin")),
			text(response.path("provider")),
			date(response.path("listed_date")),
			text(response.path("index_name")),
			date(response.path("as_of")),
			text(classification.path("asset_path")),
			text(classification.path("market_path")),
			text(classification.path("theme_code")),
			decimal(classification.path("yield_multiple")),
			decimal(returns.path("1M")),
			decimal(returns.path("3M")),
			decimal(returns.path("1Y")),
			decimal(returns.path("2Y")),
			integer(response.path("distributions").path("ttm_pay_count")));
	}

	/** 문자열·숫자 값을 앞뒤 공백 없이 읽는다. 객체·배열·불리언과 빈 문자열은 {@code null} */
	private static String text(JsonNode node) {
		if (!node.isString() && !node.isNumber()) {
			return null;
		}
		String value = node.asString().strip();
		return value.isEmpty() ? null : value;
	}

	/** 숫자와 숫자로 읽을 수 있는 문자열만 읽는다 */
	private static BigDecimal decimal(JsonNode node) {
		if (node.isNumber()) {
			return node.decimalValue();
		}
		String value = text(node);
		if (value == null) {
			return null;
		}
		try {
			return new BigDecimal(value);
		} catch (NumberFormatException e) {
			return null;
		}
	}

	/** 정수로 떨어지는 숫자만 읽는다. 2.5처럼 소수가 남으면 {@code null} */
	private static Integer integer(JsonNode node) {
		BigDecimal value = decimal(node);
		if (value == null) {
			return null;
		}
		try {
			return value.intValueExact();
		} catch (ArithmeticException e) {
			return null;
		}
	}

	private static LocalDate date(JsonNode node) {
		String value = text(node);
		if (value == null) {
			return null;
		}
		for (DateTimeFormatter format : DATE_FORMATS) {
			try {
				return LocalDate.parse(value, format);
			} catch (DateTimeParseException e) {
				// 다음 형식으로 읽어 본다
			}
		}
		return null;
	}
}
