package com.ssafy.etf.datacollect;

import java.time.LocalDate;

import tools.jackson.databind.JsonNode;

/**
 * ETFro 종목 응답({@code /etf/{코드}.json})에서 종목코드와 상장폐지일({@code delisted.date}, {@code yyyyMMdd} 숫자)을 읽는다(field-mapping.md
 * 상장폐지일). 상장폐지 종목의 JSON에만 {@code delisted}가 있다. 키 없음·{@code null}·날짜가 아닌 값은 {@code null}로 읽는다.
 * 상품 정보 파서({@link EtfroProductDetailParser})와 따로 둔다. 상장폐지 종목 JSON은 상품 정보 칼럼이 비어 있어 그 검증을 거치지 않는다.
 */
public final class EtfroDelistedDateParser {

	private static final int TICKER_LENGTH = 6;

	/**
	 * @param code 응답 종목코드. 없으면 {@code null}
	 * @param delistedOn 상장폐지일. 못 찾으면 {@code null}
	 */
	public record Result(String code, LocalDate delistedOn) {
	}

	private EtfroDelistedDateParser() {
		// 인스턴스를 만들지 않는다
	}

	/** {@link EtfroProductParser#readTree}로 읽은 트리를 받는다 */
	public static Result parse(JsonNode response) {
		return new Result(EtfroProductParser.text(response.path("code"), TICKER_LENGTH),
			EtfroProductParser.date(response.path("delisted").path("date")));
	}
}
