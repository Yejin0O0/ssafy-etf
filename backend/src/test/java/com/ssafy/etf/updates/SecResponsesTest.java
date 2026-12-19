package com.ssafy.etf.updates;

import static org.assertj.core.api.Assertions.*;

import java.time.Instant;
import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.ssafy.etf.datacollect.BatchErrorType;

/**
 * SEC EDGAR 응답 해석 (updates-sources.md 3절, Issue #346). 응답은 실제 형식을 흉내 낸 가짜 값이다.
 */
class SecResponsesTest {

	@Test
	@DisplayName("티커 목록은 CIK의 앞 0을 떼고, 티커의 '.'을 '-'로 맞춘다")
	void parsesCompanyTickers() {
		String body = """
			{"0":{"cik_str":1000001,"ticker":"AAA","title":"Fake A Inc."},
			"1":{"cik_str":"0001000002","ticker":"BRK.B","title":"Fake B"}}
			""";

		assertThat(SecResponses.parseCompanyTickers(body)).containsExactly(
			new UpdateCompanyEntry(CompanyMarket.US, "AAA", null, "1000001", "Fake A Inc."),
			new UpdateCompanyEntry(CompanyMarket.US, "BRK-B", null, "1000002", "Fake B"));
	}

	@Test
	@DisplayName("submissions의 최근 공시를 열 순서대로 읽고 항목 번호를 나눈다. 접수 시각이 이상한 한 건은 건너뛴다")
	void parsesSubmissions() {
		String body = """
			{"cik":"1000001","name":"Fake A Inc.","filings":{"recent":{
				"accessionNumber":["0001000001-26-000010","0001000001-26-000009","0001000001-26-000008"],
				"form":["8-K","10-Q","8-K"],
				"items":["2.02,9.01","","1.03"],
				"acceptanceDateTime":["2026-11-17T21:20:51.000Z","2026-11-10T12:00:00.000Z","bad"],
				"primaryDocument":["a8k.htm","q.htm","b.htm"]}}}
			""";

		assertThat(SecResponses.parseSubmissions(body)).containsExactly(
			new SecFiling("0001000001-26-000010", "8-K", List.of("2.02", "9.01"),
				Instant.parse("2026-11-17T21:20:51Z"), "a8k.htm"),
			new SecFiling("0001000001-26-000009", "10-Q", List.of(), Instant.parse("2026-11-10T12:00:00Z"),
				"q.htm"));
	}

	@Test
	@DisplayName("submissions에 공시 목록 배열이 없으면 빈 목록이 아니라 검증 실패(④)다")
	void submissionsWithoutFilingsIsValidationFailure() {
		assertThatThrownBy(() -> SecResponses.parseSubmissions("{\"cik\":\"1000001\"}"))
			.isInstanceOfSatisfying(UpdateCallException.class,
				e -> assertThat(e.errorType()).isEqualTo(BatchErrorType.VALIDATION));
	}

	@Test
	@DisplayName("판정에 쓰는 열(items 등)이 없거나 길이가 다르면 검증 실패(④)다")
	void submissionsWithMissingColumnIsValidationFailure() {
		String body = """
			{"filings":{"recent":{"accessionNumber":["0001000001-26-000010"],"form":["8-K"],
				"acceptanceDateTime":["2026-11-17T21:20:51.000Z"],"primaryDocument":["a8k.htm"]}}}
			""";

		assertThatThrownBy(() -> SecResponses.parseSubmissions(body))
			.isInstanceOfSatisfying(UpdateCallException.class,
				e -> assertThat(e.errorType()).isEqualTo(BatchErrorType.VALIDATION));
	}

	@Test
	@DisplayName("공시 색인에서 문서 유형이 EX-99.1인 파일을 찾는다. 파일 이름이 달라도, 꺾쇠가 엔터티로 와도 찾는다")
	void findsExhibitByType() {
		String headers = """
			<html><body><pre>
			&lt;DOCUMENT&gt;
			&lt;TYPE&gt;8-K
			&lt;SEQUENCE&gt;1
			&lt;FILENAME&gt;a8k.htm
			&lt;/DOCUMENT&gt;
			&lt;DOCUMENT&gt;
			&lt;TYPE&gt;EX-99.1
			&lt;SEQUENCE&gt;2
			&lt;FILENAME&gt;fakeq3release.htm
			&lt;DESCRIPTION&gt;PRESS RELEASE
			&lt;/DOCUMENT&gt;
			</pre></body></html>
			""";

		assertThat(SecResponses.fileOfType(headers, "EX-99.1")).contains("fakeq3release.htm");
		assertThat(SecResponses.fileOfType("<TYPE>EX-99.1\n<FILENAME>x.htm", "EX-99.1")).contains("x.htm");
		assertThat(SecResponses.fileOfType(headers, "EX-99.2")).isEmpty();
	}
}
