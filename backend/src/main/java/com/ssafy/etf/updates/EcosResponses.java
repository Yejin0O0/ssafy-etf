package com.ssafy.etf.updates;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Set;

import com.ssafy.etf.datacollect.BatchErrorType;

import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * ECOS 통계 조회 응답 읽기 (updates-sources.md 5절). 성공은 {@code StatisticSearch.row}, 실패는 {@code RESULT.CODE}로 온다.
 * <ul>
 *   <li>{@code INFO-200}(자료 없음)은 빈 결과다.</li>
 *   <li>{@code INFO-100}(인증키 오류)과 요청 형식 오류는 ③, 서버·DB 오류와 과다 호출({@code ERROR-400}·{@code 5xx}·{@code 6xx})은 ①이다.</li>
 *   <li>읽을 수 없는 응답과 받은 행 수가 전체 건수보다 적은 응답은 ④다. 건너뛰고 상태를 넘기면 그 사이 결정일을 다시 보지 않기 때문이다.</li>
 * </ul>
 */
final class EcosResponses {

	private static final JsonMapper JSON = JsonMapper.builder().build();
	private static final Set<String> TRANSIENT_CODES = Set.of("ERROR-400", "ERROR-500", "ERROR-600", "ERROR-601",
		"ERROR-602");

	private EcosResponses() {
		// 인스턴스를 만들지 않는다
	}

	/** 하루의 기준금리(연 %) */
	record BaseRate(LocalDate date, BigDecimal value) {
	}

	/** 날짜 순 */
	static List<BaseRate> parseBaseRates(String body) {
		JsonNode root;
		try {
			root = JSON.readTree(body);
		} catch (JacksonException e) {
			throw invalid("JSON이 아니다");
		}
		if (root == null || !root.isObject()) {
			throw invalid("JSON 객체가 아니다");
		}
		JsonNode result = root.get("RESULT");
		if (result != null) {
			String code = result.path("CODE").asString("");
			if ("INFO-200".equals(code)) {
				return List.of();
			}
			BatchErrorType type = TRANSIENT_CODES.contains(code)
				? BatchErrorType.TRANSIENT_CALL
				: BatchErrorType.AUTH_REQUEST;
			throw new UpdateCallException(type, "ECOS 오류 코드 " + code);
		}
		JsonNode search = root.get("StatisticSearch");
		JsonNode rows = search == null ? null : search.get("row");
		if (rows == null || !rows.isArray()) {
			throw invalid("StatisticSearch.row가 없다");
		}
		if (search.path("list_total_count").asInt(-1) > rows.size()) {
			throw invalid("받은 행이 전체 건수보다 적다");
		}
		List<BaseRate> rates = new ArrayList<>();
		for (JsonNode row : rows) {
			try {
				rates.add(new BaseRate(LocalDate.parse(row.path("TIME").asString(""), DateTimeFormatter.BASIC_ISO_DATE),
					new BigDecimal(row.path("DATA_VALUE").asString(""))));
			} catch (DateTimeParseException | NumberFormatException e) {
				throw invalid("날짜나 값을 읽을 수 없는 행이 있다");
			}
		}
		rates.sort(Comparator.comparing(BaseRate::date));
		return rates;
	}

	private static UpdateCallException invalid(String reason) {
		return new UpdateCallException(BatchErrorType.VALIDATION, "ECOS 응답을 읽을 수 없다: " + reason);
	}
}
