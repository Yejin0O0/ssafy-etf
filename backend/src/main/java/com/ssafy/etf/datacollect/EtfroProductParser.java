package com.ssafy.etf.datacollect;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.List;

import tools.jackson.databind.JsonNode;

/**
 * ETFro 종목 응답({@code /etf/{코드}.json})에서 기본 속성과 분류 원본을 읽는다. 원본의 키 없음·{@code null}·빈 문자열, 날짜가 아닌 날짜 값,
 * 숫자가 아닌 숫자 값, 칼럼에 담을 수 없는 값은 {@code null}로 읽고, 숫자 0은 0으로 읽는다(field-mapping.md 공통 결측 규칙).
 */
public final class EtfroProductParser {

	/** 날짜는 {@code 20261118}(숫자·문자)과 {@code 2026-11-18}을 읽는다 */
	private static final List<DateTimeFormatter> DATE_FORMATS = List.of(DateTimeFormatter.BASIC_ISO_DATE,
		DateTimeFormatter.ISO_LOCAL_DATE);

	/** 칼럼 길이·자릿수(V5 {@code etf}). 넘는 값은 형식 오류로 보고 {@code null}로 읽는다 */
	private static final int ISIN_LENGTH = 12;
	private static final int ISSUER_LENGTH = 100;
	private static final int NAME_LENGTH = 200;
	private static final int THEME_CODE_LENGTH = 10;
	private static final int YIELD_MULTIPLE_PRECISION = 5;
	private static final int YIELD_MULTIPLE_SCALE = 2;
	private static final int RATE_PRECISION = 10;
	private static final int RATE_SCALE = 6;

	private EtfroProductParser() {
		// 인스턴스를 만들지 않는다
	}

	public static EtfroProduct parse(JsonNode response) {
		JsonNode classification = response.path("classification");
		JsonNode returns = response.path("returns_pct");
		return new EtfroProduct(
			text(response.path("isin"), ISIN_LENGTH),
			text(response.path("provider"), ISSUER_LENGTH),
			date(response.path("listed_date")),
			text(response.path("index_name"), NAME_LENGTH),
			date(response.path("as_of")),
			text(classification.path("asset_path"), NAME_LENGTH),
			text(classification.path("market_path"), NAME_LENGTH),
			text(classification.path("theme_code"), THEME_CODE_LENGTH),
			decimal(classification.path("yield_multiple"), YIELD_MULTIPLE_PRECISION, YIELD_MULTIPLE_SCALE),
			decimal(returns.path("1M"), RATE_PRECISION, RATE_SCALE),
			decimal(returns.path("3M"), RATE_PRECISION, RATE_SCALE),
			decimal(returns.path("1Y"), RATE_PRECISION, RATE_SCALE),
			decimal(returns.path("2Y"), RATE_PRECISION, RATE_SCALE),
			integer(response.path("distributions").path("ttm_pay_count")));
	}

	/**
	 * 문자열 값만 앞뒤 공백 없이 읽는다. 숫자·객체·배열·불리언, 빈 문자열, 칼럼 길이를 넘는 값은 {@code null}이다. 숫자는 받지 않는다:
	 * {@code theme_code} 0108001이 숫자로 오면 앞자리 0이 사라져 다른 값이 된다.
	 */
	private static String text(JsonNode node, int maxLength) {
		String value = rawText(node);
		return value == null || value.length() > maxLength ? null : value;
	}

	private static String rawText(JsonNode node) {
		if (!node.isString()) {
			return null;
		}
		String value = node.stringValue().strip();
		return value.isEmpty() ? null : value;
	}

	/** 숫자와 숫자로 읽을 수 있는 문자열을 읽는다. 칼럼 범위를 넘으면 {@code null} */
	private static BigDecimal decimal(JsonNode node, int precision, int scale) {
		BigDecimal value = number(node);
		if (value == null || value.setScale(scale, RoundingMode.HALF_UP).precision() - scale > precision - scale) {
			return null;
		}
		return value;
	}

	private static BigDecimal number(JsonNode node) {
		if (node.isNumber()) {
			return node.decimalValue();
		}
		String value = rawText(node);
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
		BigDecimal value = number(node);
		if (value == null) {
			return null;
		}
		try {
			return value.intValueExact();
		} catch (ArithmeticException e) {
			return null;
		}
	}

	/** 문자열이나 정수로 떨어지는 숫자({@code 20261118}, {@code 20261118.0})를 날짜로 읽는다 */
	private static LocalDate date(JsonNode node) {
		String value = node.isNumber() ? plainInteger(node.decimalValue()) : rawText(node);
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

	private static String plainInteger(BigDecimal value) {
		try {
			return value.toBigIntegerExact().toString();
		} catch (ArithmeticException e) {
			return null;
		}
	}
}
