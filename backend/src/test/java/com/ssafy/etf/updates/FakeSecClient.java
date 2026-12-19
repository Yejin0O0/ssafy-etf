package com.ssafy.etf.updates;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import com.ssafy.etf.datacollect.BatchErrorType;

/**
 * 가짜 SEC EDGAR. 응답은 실제 형식을 흉내 낸 가짜 값이다.
 */
class FakeSecClient implements SecClient {

	final Map<String, List<SecFiling>> filings = new HashMap<>();
	final Map<String, String> files = new HashMap<>();
	final List<String> calls = new ArrayList<>();
	BatchErrorType failure;
	/** SEC에 없는 CIK(404 → ④) */
	final java.util.Set<String> missingCiks = new java.util.HashSet<>();
	/** 이 CIK는 읽을 수 없는 목록(JSON이 아님)을 준다 */
	final java.util.Set<String> malformedCiks = new java.util.HashSet<>();

	@Override
	public String companyTickers() {
		throw new UnsupportedOperationException("이 테스트는 티커 목록을 받지 않는다");
	}

	@Override
	public String submissions(String cik) {
		calls.add("submissions:" + cik);
		if (failure != null) {
			throw new UpdateCallException(failure, "가짜 SEC 실패");
		}
		if (missingCiks.contains(cik)) {
			throw new UpdateCallException(BatchErrorType.VALIDATION, "가짜 SEC 404");
		}
		if (malformedCiks.contains(cik)) {
			return "<html>Service Unavailable</html>";
		}
		StringBuilder accession = new StringBuilder();
		StringBuilder form = new StringBuilder();
		StringBuilder items = new StringBuilder();
		StringBuilder accepted = new StringBuilder();
		StringBuilder primary = new StringBuilder();
		for (SecFiling filing : filings.getOrDefault(cik, List.of())) {
			String sep = accession.isEmpty() ? "" : ",";
			accession.append(sep).append('"').append(filing.accessionNumber()).append('"');
			form.append(sep).append('"').append(filing.form()).append('"');
			items.append(sep).append('"').append(String.join(",", filing.items())).append('"');
			accepted.append(sep).append('"').append(filing.acceptedAt()).append('"');
			primary.append(sep).append('"').append(filing.primaryDocument()).append('"');
		}
		return "{\"filings\":{\"recent\":{\"accessionNumber\":[" + accession + "],\"form\":[" + form
			+ "],\"items\":[" + items + "],\"acceptanceDateTime\":[" + accepted + "],\"primaryDocument\":["
			+ primary + "]}}}";
	}

	@Override
	public String archive(String cik, String accessionNumber, String fileName) {
		calls.add("archive:" + fileName);
		String file = files.get(fileName);
		if (file == null) {
			throw new UpdateCallException(BatchErrorType.VALIDATION, "가짜 SEC 404");
		}
		return file;
	}
}
