package com.ssafy.etf.updates;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import com.ssafy.etf.datacollect.BatchErrorType;

/**
 * 가짜 Open DART. 공시는 접수일과 공시유형으로 거르고, 고유번호를 주면 그 기업만 준다. 응답은 실제 형식을 흉내 낸 가짜 값이다.
 */
class FakeDartClient implements DartClient {

	record Filing(String corpCode, String reportName, String receiptNo, LocalDate date, String type) {
	}

	final List<Filing> filings = new ArrayList<>();
	final Map<String, byte[]> documents = new HashMap<>();
	final List<DartListQuery> listCalls = new ArrayList<>();
	final List<String> documentCalls = new ArrayList<>();
	/** 이 호출 이름(list, list-corp, list-corp:고유번호, document)이 오면 실패한다 */
	final Map<String, BatchErrorType> failures = new HashMap<>();

	void add(String corpCode, String reportName, String receiptNo, LocalDate date, String type) {
		filings.add(new Filing(corpCode, reportName, receiptNo, date, type));
	}

	@Override
	public byte[] corpCodes() {
		throw new UnsupportedOperationException("이 테스트는 고유번호 목록을 받지 않는다");
	}

	@Override
	public String list(DartListQuery query) {
		listCalls.add(query);
		failIf(query.corpCode() == null ? "list" : "list-corp");
		failIf("list-corp:" + query.corpCode());
		List<Filing> matched = filings.stream()
			.filter(filing -> filing.type().equals(query.disclosureType()))
			.filter(filing -> !filing.date().isBefore(query.from()) && !filing.date().isAfter(query.to()))
			.filter(filing -> query.corpCode() == null || filing.corpCode().equals(query.corpCode()))
			.toList();
		if (matched.isEmpty()) {
			return "{\"status\":\"013\",\"message\":\"조회된 데이타가 없습니다.\"}";
		}
		StringBuilder list = new StringBuilder();
		for (Filing filing : matched) {
			if (!list.isEmpty()) {
				list.append(',');
			}
			list.append("{\"corp_code\":\"").append(filing.corpCode()).append("\",\"report_nm\":\"")
				.append(filing.reportName()).append("\",\"rcept_no\":\"").append(filing.receiptNo())
				.append("\",\"rcept_dt\":\"").append(filing.date().format(DateTimeFormatter.BASIC_ISO_DATE))
				.append("\"}");
		}
		return "{\"status\":\"000\",\"page_no\":1,\"total_page\":1,\"list\":[" + list + "]}";
	}

	@Override
	public byte[] document(String receiptNo) {
		documentCalls.add(receiptNo);
		failIf("document");
		byte[] document = documents.get(receiptNo);
		if (document == null) {
			return "<result><status>014</status><message>파일이 존재하지 않습니다.</message></result>"
				.getBytes(StandardCharsets.UTF_8);
		}
		return document;
	}

	private void failIf(String call) {
		BatchErrorType type = failures.get(call);
		if (type != null) {
			throw new UpdateCallException(type, "가짜 DART 실패: " + call);
		}
	}
}
