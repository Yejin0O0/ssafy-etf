package com.ssafy.etf.datacollect;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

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

	/** 숫자 문자열 길이·지수 상한. 칼럼에 담을 수 있는 값보다 넉넉하다 */
	private static final int MAX_NUMBER_LENGTH = 64;
	private static final int MAX_EXPONENT = 64;

	/** MySQL {@code DATE} 범위 */
	private static final int MIN_YEAR = 1000;
	private static final int MAX_YEAR = 9999;
	private static final int BASIC_DATE_LENGTH = 8;

	/** 소수를 double이 아니라 BigDecimal로 읽어 원본 자릿수를 보존한다 */
	private static final JsonMapper JSON = JsonMapper.builder()
		.enable(DeserializationFeature.USE_BIG_DECIMAL_FOR_FLOATS)
		.build();

	/** BigDecimal로 읽을 수 없는 숫자 토큰이 있을 때 다시 읽는 설정. 그 숫자는 double 무한대·0이 되어 아래 검사에서 {@code null}이 된다 */
	private static final JsonMapper DOUBLE_JSON = JsonMapper.builder().build();

	private static final Logger log = LoggerFactory.getLogger(EtfroProductParser.class);

	private EtfroProductParser() {
		// 인스턴스를 만들지 않는다
	}

	/**
	 * ETFro 응답 본문을 소수 자릿수를 보존해 읽는다. {@link #parse}에 넘길 트리는 이 메서드로 만든다. 기본 {@link JsonMapper}는 소수를 double로
	 * 읽어 1.0000000000000001이 1.0이 되므로, 추종 배수가 정확히 1인지 가릴 수 없다.
	 */
	public static JsonNode readTree(String body) {
		try {
			return JSON.readTree(body);
		} catch (NumberFormatException e) {
			// 1e2147483648처럼 BigDecimal 범위를 넘는 숫자 토큰 하나로 응답 전체를 버리지 않는다. double로 다시 읽으면 그 필드만 null이 되고,
			// 소수 추종 배수는 정확한지 알 수 없어 미확인이 된다
			log.warn("ETFro 응답에 BigDecimal로 읽을 수 없는 숫자가 있어 double로 다시 읽는다");
			return DOUBLE_JSON.readTree(body);
		}
	}

	/** 응답 트리에서 기본 속성과 분류 원본을 읽는다. 트리는 {@link #readTree}로 만든다 */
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
			exactDecimal(classification.path("yield_multiple"), YIELD_MULTIPLE_PRECISION, YIELD_MULTIPLE_SCALE),
			roundedDecimal(returns.path("1M"), RATE_PRECISION, RATE_SCALE),
			roundedDecimal(returns.path("3M"), RATE_PRECISION, RATE_SCALE),
			roundedDecimal(returns.path("1Y"), RATE_PRECISION, RATE_SCALE),
			roundedDecimal(returns.path("2Y"), RATE_PRECISION, RATE_SCALE),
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

	/**
	 * 추종 배수를 읽는다. 소수부가 칼럼 자리보다 길어 반올림해야 담기는 값과 double로 읽힌 값은 {@code null}이다. 1.004가 1.00으로 저장되면 배수 1로 읽혀 레버리지·인버스
	 * 판정과 카드 안전 필터를 잘못 통과하기 때문이다.
	 */
	private static BigDecimal exactDecimal(JsonNode node, int precision, int scale) {
		// double로 읽힌 소수는 이미 자릿수를 잃었을 수 있어 정확한 값인지 알 수 없다
		if (node.isDouble() || node.isFloat()) {
			// readTree를 거치지 않으면 모든 종목의 배수가 조용히 미확인이 되므로 알아챌 수 있게 남긴다(종목코드·값은 남기지 않는다)
			log.warn("추종 배수가 double로 읽혀 미확인으로 둔다. 응답은 EtfroProductParser.readTree로 읽어야 한다");
			return null;
		}
		BigDecimal value = number(node);
		if (value == null || value.stripTrailingZeros().scale() > scale) {
			return null;
		}
		return fitsIntegerDigits(value, precision, scale) ? value : null;
	}

	/** 비율을 칼럼 소수 자리로 반올림해 읽는다. 정수부가 칼럼 범위를 넘으면 {@code null} */
	private static BigDecimal roundedDecimal(JsonNode node, int precision, int scale) {
		BigDecimal value = number(node);
		if (value == null) {
			return null;
		}
		BigDecimal rounded = value.setScale(scale, RoundingMode.HALF_UP);
		return fitsIntegerDigits(rounded, precision, scale) ? rounded : null;
	}

	private static boolean fitsIntegerDigits(BigDecimal value, int precision, int scale) {
		BigDecimal stripped = value.stripTrailingZeros();
		return stripped.precision() - stripped.scale() <= precision - scale;
	}

	/**
	 * 숫자와 숫자로 읽을 수 있는 문자열을 읽는다. 길이가 {@value #MAX_NUMBER_LENGTH}자를 넘거나 지수가 {@value #MAX_EXPONENT}를 넘는 값은
	 * {@code null}이다. 무한대도 {@code null}이다. {@code 1e2147483647} 같은 값을 자릿수 변환에 넘기면 큰 메모리를 쓰거나 산술 예외가 나기 때문이다.
	 */
	private static BigDecimal number(JsonNode node) {
		BigDecimal value;
		if (node.isNumber()) {
			// JSON 숫자 1e400은 double 무한대로 읽혀 BigDecimal로 바꿀 수 없다
			if ((node.isDouble() || node.isFloat()) && !Double.isFinite(node.doubleValue())) {
				return null;
			}
			value = node.decimalValue();
		} else {
			String text = rawText(node);
			if (text == null || text.length() > MAX_NUMBER_LENGTH) {
				return null;
			}
			try {
				value = new BigDecimal(text);
			} catch (NumberFormatException e) {
				return null;
			}
		}
		return value.scale() < -MAX_EXPONENT || value.scale() > MAX_EXPONENT ? null : value;
	}

	/** 정수로 떨어지는 숫자만 읽는다. 2.5처럼 소수가 남거나 int 범위를 넘으면 {@code null} */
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

	/**
	 * 문자열이나 정수로 떨어지는 숫자({@code 20261118}, {@code 20261118.0})를 날짜로 읽는다. MySQL {@code DATE} 범위(1000~9999년) 밖이면
	 * {@code null}이다.
	 */
	private static LocalDate date(JsonNode node) {
		String value = node.isNumber() ? basicDate(node) : rawText(node);
		if (value == null) {
			return null;
		}
		for (DateTimeFormatter format : DATE_FORMATS) {
			try {
				LocalDate date = LocalDate.parse(value, format);
				return date.getYear() < MIN_YEAR || date.getYear() > MAX_YEAR ? null : date;
			} catch (DateTimeParseException e) {
				// 다음 형식으로 읽어 본다
			}
		}
		return null;
	}

	/** 8자리 정수 숫자만 {@code yyyyMMdd} 문자열로 바꾼다 */
	private static String basicDate(JsonNode node) {
		BigDecimal value = number(node);
		if (value == null) {
			return null;
		}
		BigDecimal stripped = value.stripTrailingZeros();
		if (stripped.scale() > 0 || stripped.precision() - stripped.scale() != BASIC_DATE_LENGTH) {
			return null;
		}
		return stripped.toPlainString();
	}
}
