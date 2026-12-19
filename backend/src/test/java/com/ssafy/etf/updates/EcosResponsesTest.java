package com.ssafy.etf.updates;

import static org.assertj.core.api.Assertions.*;

import java.math.BigDecimal;
import java.time.LocalDate;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import com.ssafy.etf.datacollect.BatchErrorType;

/**
 * ECOS 응답 읽기 (updates-sources.md 5절, Issue #350). 응답은 실제 모양을 본뜬 가짜 값이다.
 */
class EcosResponsesTest {

	@Test
	@DisplayName("StatisticSearch.row의 날짜와 값을 날짜 순으로 읽는다")
	void parsesRowsInDateOrder() {
		String body = """
			{"StatisticSearch":{"list_total_count":2,"row":[
			{"STAT_CODE":"722Y001","ITEM_CODE1":"0101000","UNIT_NAME":"연%","TIME":"20970302","DATA_VALUE":"2.75"},
			{"STAT_CODE":"722Y001","ITEM_CODE1":"0101000","UNIT_NAME":"연%","TIME":"20970301","DATA_VALUE":"2.5"}]}}
			""";

		assertThat(EcosResponses.parseBaseRates(body)).containsExactly(
			new EcosResponses.BaseRate(LocalDate.of(2097, 3, 1), new BigDecimal("2.5")),
			new EcosResponses.BaseRate(LocalDate.of(2097, 3, 2), new BigDecimal("2.75")));
	}

	@Test
	@DisplayName("자료 없음(INFO-200)은 빈 결과다")
	void noDataIsEmpty() {
		assertThat(EcosResponses.parseBaseRates(
			"{\"RESULT\":{\"CODE\":\"INFO-200\",\"MESSAGE\":\"해당하는 데이터가 없습니다.\"}}")).isEmpty();
	}

	@ParameterizedTest(name = "{0} → {1}")
	@CsvSource({"INFO-100, AUTH_REQUEST", "ERROR-100, AUTH_REQUEST", "ERROR-301, AUTH_REQUEST",
		"ERROR-500, TRANSIENT_CALL", "ERROR-602, TRANSIENT_CALL"})
	@DisplayName("인증키·요청 오류는 ③, 서버 오류와 과다 호출은 ①이다")
	void mapsErrorCodes(String code, BatchErrorType type) {
		assertThatThrownBy(() -> EcosResponses.parseBaseRates(
			"{\"RESULT\":{\"CODE\":\"" + code + "\",\"MESSAGE\":\"가짜\"}}"))
			.isInstanceOfSatisfying(UpdateCallException.class, e -> {
				assertThat(e.errorType()).isEqualTo(type);
				assertThat(e.getMessage()).contains(code);
			});
	}

	@ParameterizedTest
	@CsvSource(delimiter = '|', textBlock = """
		<html></html>
		{"StatisticSearch":{"list_total_count":3,"row":[{"TIME":"20970301","DATA_VALUE":"2.5"}]}}
		{"StatisticSearch":{"list_total_count":1,"row":[{"TIME":"2097-03-01","DATA_VALUE":"2.5"}]}}
		{"StatisticSearch":{"list_total_count":1,"row":[{"TIME":"20970301","DATA_VALUE":""}]}}
		""")
	@DisplayName("읽을 수 없거나 전체 건수보다 적게 온 응답은 ④ 검증 실패다")
	void rejectsInvalidResponse(String body) {
		assertThatThrownBy(() -> EcosResponses.parseBaseRates(body)).isInstanceOfSatisfying(
			UpdateCallException.class, e -> assertThat(e.errorType()).isEqualTo(BatchErrorType.VALIDATION));
	}
}
