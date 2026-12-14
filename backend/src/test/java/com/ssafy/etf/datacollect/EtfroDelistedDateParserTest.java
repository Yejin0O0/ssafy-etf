package com.ssafy.etf.datacollect;

import static org.assertj.core.api.Assertions.*;

import java.time.LocalDate;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * ETFro 상장폐지 종목 JSON에서 종목코드와 폐지일({@code delisted.date})을 읽는다 (Issue #258, field-mapping.md 상장폐지일). 응답은 가짜 값이다.
 */
class EtfroDelistedDateParserTest {

	@Test
	@DisplayName("delisted.date의 yyyyMMdd 숫자를 폐지일로 읽는다")
	void readsDelistedDate() {
		EtfroDelistedDateParser.Result result = parse("{\"code\":\"900001\",\"delisted\":{\"date\":20970305}}");

		assertThat(result.code()).isEqualTo("900001");
		assertThat(result.delistedOn()).isEqualTo(LocalDate.of(2097, 3, 5));
	}

	@Test
	@DisplayName("delisted가 없으면 폐지일은 비어 있다")
	void returnsNullWhenDelistedMissing() {
		EtfroDelistedDateParser.Result result = parse("{\"code\":\"900001\",\"as_of\":20970305}");

		assertThat(result.code()).isEqualTo("900001");
		assertThat(result.delistedOn()).isNull();
	}

	@ParameterizedTest
	@ValueSource(strings = {"{\"code\":\"900001\",\"delisted\":{}}", "{\"code\":\"900001\",\"delisted\":null}",
		"{\"code\":\"900001\",\"delisted\":{\"date\":null}}", "{\"code\":\"900001\",\"delisted\":{\"date\":\"\"}}",
		"{\"code\":\"900001\",\"delisted\":{\"date\":20971399}}", "{\"code\":\"900001\",\"delisted\":{\"date\":2097}}"})
	@DisplayName("폐지일이 비었거나 날짜가 아니면 비어 있다")
	void returnsNullForInvalidDate(String body) {
		assertThat(parse(body).delistedOn()).isNull();
	}

	@Test
	@DisplayName("종목코드가 없으면 비어 있다")
	void returnsNullCodeWhenMissing() {
		assertThat(parse("{\"delisted\":{\"date\":20970305}}").code()).isNull();
	}

	private static EtfroDelistedDateParser.Result parse(String body) {
		return EtfroDelistedDateParser.parse(EtfroProductParser.readTree(body));
	}
}
