package com.ssafy.etf.datacollect;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * KRX 일별 시세 응답을 저장 전에 검증한다 (data-pipeline.md 검증 규칙의 KRX 행, field-mapping.md KRX 절). 원본 값은 문자열이고, 키 없음·
 * {@code null}·빈 문자열은 결측({@code null})이다. 기준값(90%, 1%)은 시작값이다.
 */
public final class KrxDayValidator {

	static final String NO_ROWS = "거래일인데 0건";
	static final String BASE_DATE_MISSING = "응답 기준일(BAS_DD) 없음";
	static final String BASE_DATE_MISMATCH = "응답 기준일이 요청 날짜와 다름";
	static final String ROW_COUNT_TOO_LOW = "수집 건수가 직전 거래일의 90% 미만";
	static final String TOO_MANY_EXCLUDED_ROWS = "검증에서 제외한 행이 1% 초과";

	private static final DateTimeFormatter BAS_DD = DateTimeFormatter.BASIC_ISO_DATE;
	private static final int TICKER_LENGTH = 6;

	private KrxDayValidator() {
		// 인스턴스를 만들지 않는다
	}

	/**
	 * @param baseDate 요청한 기준일
	 * @param rows 응답의 {@code OutBlock_1} 행
	 * @param previousCount 직전 거래일 KRX 성공 이력의 받은 행 수. 없으면 {@code null}(90% 검사 불가)
	 */
	public static KrxDayValidation validate(LocalDate baseDate, List<Map<String, String>> rows,
		Integer previousCount) {
		if (rows.isEmpty()) {
			return new KrxDayValidation.NotReflected(NO_ROWS);
		}
		String expected = baseDate.format(BAS_DD);
		for (Map<String, String> row : rows) {
			String basDd = text(row, "BAS_DD");
			if (basDd == null) {
				return new KrxDayValidation.NotReflected(BASE_DATE_MISSING);
			}
			if (!basDd.equals(expected)) {
				return new KrxDayValidation.NotReflected(BASE_DATE_MISMATCH);
			}
		}
		int total = rows.size();
		if (previousCount != null && (long)total * 10 < (long)previousCount * 9) {
			return new KrxDayValidation.Rejected(ROW_COUNT_TOO_LOW, total, 0);
		}

		int unidentified = 0;
		List<Map<String, String>> identified = new ArrayList<>();
		for (Map<String, String> row : rows) {
			String ticker = text(row, "ISU_CD");
			if (ticker == null || ticker.length() != TICKER_LENGTH) {
				unidentified++;
			} else {
				identified.add(row);
			}
		}
		Map<String, Long> tickerCounts = identified.stream()
			.collect(Collectors.groupingBy(row -> text(row, "ISU_CD"), Collectors.counting()));

		Map<String, String> excluded = new LinkedHashMap<>();
		int excludedRows = unidentified;
		int navNulled = 0;
		List<KrxPriceRow> accepted = new ArrayList<>();
		for (Map<String, String> row : identified) {
			String ticker = text(row, "ISU_CD");
			String reason = exclusionReason(row, tickerCounts.get(ticker));
			if (reason != null) {
				excluded.putIfAbsent(ticker, reason);
				excludedRows++;
				continue;
			}
			BigDecimal nav = decimal(row, "NAV");
			if (nav == null || nav.signum() <= 0) {
				nav = null;
				navNulled++;
			}
			accepted.add(new KrxPriceRow(ticker, text(row, "ISU_NM"), text(row, "IDX_IND_NM"),
				integer(row, "TDD_CLSPRC"), integer(row, "CMPPREVDD_PRC"), decimal(row, "FLUC_RT"),
				integer(row, "TDD_OPNPRC"), integer(row, "TDD_HGPRC"), integer(row, "TDD_LWPRC"),
				integer(row, "ACC_TRDVOL"), integer(row, "ACC_TRDVAL"), integer(row, "MKTCAP"),
				integer(row, "INVSTASST_NETASST_TOTAMT"), nav, integer(row, "LIST_SHRS")));
		}
		if ((long)excludedRows * 100 > total) {
			return new KrxDayValidation.Rejected(TOO_MANY_EXCLUDED_ROWS, total, excludedRows);
		}
		return new KrxDayValidation.Accepted(accepted, excluded, unidentified, excludedRows, total,
			previousCount == null, navNulled);
	}

	private static String exclusionReason(Map<String, String> row, long sameTickerRows) {
		if (sameTickerRows > 1) {
			return "같은 종목코드가 2행 이상";
		}
		if (text(row, "ISU_NM") == null) {
			return "종목명 없음";
		}
		Long close = integer(row, "TDD_CLSPRC");
		if (close == null || close <= 0) {
			return "종가가 0 이하이거나 없음";
		}
		return null;
	}

	/** 키 없음·{@code null}·빈 문자열은 {@code null}. 앞뒤 공백은 지운다 */
	private static String text(Map<String, String> row, String key) {
		String value = row.get(key);
		if (value == null) {
			return null;
		}
		String stripped = value.strip();
		return stripped.isEmpty() ? null : stripped;
	}

	/** 정수가 아니면(형식 오류·소수) {@code null} */
	private static Long integer(Map<String, String> row, String key) {
		return parse(row, key, value -> new BigDecimal(value).longValueExact());
	}

	private static BigDecimal decimal(Map<String, String> row, String key) {
		return parse(row, key, BigDecimal::new);
	}

	private static <T> T parse(Map<String, String> row, String key, Function<String, T> parser) {
		String value = text(row, key);
		if (value == null) {
			return null;
		}
		try {
			return parser.apply(value);
		} catch (ArithmeticException | NumberFormatException e) {
			return null;
		}
	}
}
