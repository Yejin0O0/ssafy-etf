package com.ssafy.etf.updates;

import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import com.ssafy.etf.datacollect.BatchErrorType;

import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * SEC EDGAR 응답을 해석한다 (updates-sources.md 3절).
 */
public final class SecResponses {

	private static final JsonMapper JSON = JsonMapper.builder().build();
	private static final List<String> SUBMISSION_COLUMNS = List.of("accessionNumber", "form", "items",
		"acceptanceDateTime", "primaryDocument");
	/** -index-headers.html의 문서 하나: TYPE 뒤에 FILENAME이 온다. 꺾쇠가 HTML 엔터티로 올 수 있다 */
	private static final Pattern DOCUMENT = Pattern.compile(
		"<TYPE>\\s*([^\\s<]+)[\\s\\S]*?<FILENAME>\\s*([^\\s<]+)");

	private SecResponses() {
		// 인스턴스를 만들지 않는다
	}

	/** 티커–CIK 목록. 티커의 '.'은 '-'로 바꾸고, 같은 티커가 여럿이면 처음 것만 둔다 */
	public static List<UpdateCompanyEntry> parseCompanyTickers(String body) {
		JsonNode root = read(body, "티커 목록");
		List<UpdateCompanyEntry> entries = new ArrayList<>();
		Set<String> seen = new HashSet<>();
		for (JsonNode node : root) {
			String ticker = node.path("ticker").asString("").strip();
			String cik = node.path("cik_str").asString("").strip();
			if (ticker.isEmpty() || cik.isEmpty()) {
				continue;
			}
			String key = UpdateTargetJudge.normalizeUsTicker(ticker);
			if (seen.add(key)) {
				String name = node.path("title").asString("").strip();
				entries.add(new UpdateCompanyEntry(CompanyMarket.US, key, null, stripZeros(cik),
					name.isEmpty() ? key : name));
			}
		}
		return entries;
	}

	public static List<SecFiling> parseSubmissions(String body) {
		JsonNode recent = read(body, "submissions").path("filings").path("recent");
		JsonNode accession = recent.path("accessionNumber");
		// 판정에 쓰는 열이 하나라도 없거나 길이가 다르면 목록을 읽지 못한 것이다. 빈 값으로 읽으면 공시를 모두 빼고 상태를 넘긴다
		for (String column : SUBMISSION_COLUMNS) {
			JsonNode values = recent.path(column);
			if (!values.isArray() || values.size() != accession.size()) {
				throw new UpdateCallException(BatchErrorType.VALIDATION, "SEC submissions 공시 목록 열이 맞지 않는다: " + column);
			}
		}
		List<SecFiling> filings = new ArrayList<>();
		for (int i = 0; i < accession.size(); i++) {
			// 접수 시각이나 접수번호가 이상한 한 건은 건너뛴다. 전체를 실패로 두면 다음 실행도 같은 곳에서 멈춘다
			Optional<Instant> acceptedAt = parseInstant(recent.path("acceptanceDateTime").path(i).asString(""));
			String accessionNumber = accession.path(i).asString("");
			if (acceptedAt.isEmpty() || accessionNumber.isBlank()) {
				continue;
			}
			String items = recent.path("items").path(i).asString("");
			filings.add(new SecFiling(accessionNumber, recent.path("form").path(i).asString(""),
				items.isBlank() ? List.of() : Arrays.stream(items.split(",")).map(String::strip).toList(),
				acceptedAt.get(), recent.path("primaryDocument").path(i).asString("")));
		}
		return filings;
	}

	/** 문서 유형이 {@code type}인 첫 파일 이름. 파일 이름으로 찾지 않는다(기업마다 다르다) */
	public static Optional<String> fileOfType(String indexHeaders, String type) {
		String text = indexHeaders.replace("&lt;", "<").replace("&gt;", ">");
		Matcher matcher = DOCUMENT.matcher(text);
		while (matcher.find()) {
			if (matcher.group(1).equalsIgnoreCase(type)) {
				return Optional.of(matcher.group(2));
			}
		}
		return Optional.empty();
	}

	private static JsonNode read(String body, String what) {
		try {
			return JSON.readTree(body == null ? "" : body);
		} catch (JacksonException e) {
			throw new UpdateCallException(BatchErrorType.VALIDATION, "SEC " + what + " JSON을 읽지 못했다");
		}
	}

	private static Optional<Instant> parseInstant(String value) {
		try {
			return Optional.of(Instant.parse(value));
		} catch (DateTimeParseException e) {
			return Optional.empty();
		}
	}

	private static String stripZeros(String cik) {
		String stripped = cik.replaceFirst("^0+(?=\\d)", "");
		return stripped.isEmpty() ? "0" : stripped;
	}
}
