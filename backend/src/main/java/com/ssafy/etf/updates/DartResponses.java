package com.ssafy.etf.updates;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.ZipInputStream;

import javax.xml.XMLConstants;
import javax.xml.stream.XMLInputFactory;
import javax.xml.stream.XMLStreamConstants;
import javax.xml.stream.XMLStreamException;
import javax.xml.stream.XMLStreamReader;

import com.ssafy.etf.datacollect.BatchErrorType;

import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Open DART 응답을 해석한다. 상태 코드는 재시도 표의 유형으로 나눈다([개발가이드](https://opendart.fss.or.kr/guide/main.do)).
 * <ul>
 *   <li>{@code 000} 정상, {@code 013} 조회된 데이터 없음.</li>
 *   <li>{@code 014} 파일 없음: 원문이 없는 공시(첨부정정 등)라 원문 없이 저장한다.</li>
 *   <li>{@code 800}(점검)·{@code 900}(정의되지 않은 오류)은 ① 일시적 실패.</li>
 *   <li>그 밖({@code 010}·{@code 011}·{@code 012} 키 오류, {@code 020} 한도 초과, {@code 100}·{@code 101} 요청 오류 등)은 ③.</li>
 * </ul>
 */
public final class DartResponses {

	private static final JsonMapper JSON = JsonMapper.builder().build();
	private static final DateTimeFormatter BASIC_DATE = DateTimeFormatter.BASIC_ISO_DATE;
	private static final Set<String> TRANSIENT = Set.of("800", "900");
	private static final Pattern STATUS = Pattern.compile("<status>\\s*(\\w+)\\s*</status>");
	private static final int MAX_CORP_CODE_BYTES = 200 * 1024 * 1024;

	private DartResponses() {
		// 인스턴스를 만들지 않는다
	}

	public static DartListPage parseList(String body) {
		JsonNode root;
		try {
			root = JSON.readTree(body == null ? "" : body);
		} catch (JacksonException e) {
			throw new UpdateCallException(BatchErrorType.VALIDATION, "DART 공시검색 응답 JSON을 읽지 못했다");
		}
		String status = root.path("status").asString("");
		if ("013".equals(status)) {
			return new DartListPage(List.of(), 0);
		}
		checkStatus(status, "공시검색");
		// 성공 응답인데 목록·쪽수가 없으면 빈 결과로 보지 않는다. 빈 결과로 넘기면 상태가 넘어가 그 구간을 다시 받지 않는다
		if (!root.path("list").isArray() || !root.path("total_page").isIntegralNumber()) {
			throw new UpdateCallException(BatchErrorType.VALIDATION, "DART 공시검색 응답에 목록이나 쪽수가 없다");
		}
		List<DartDisclosure> disclosures = new ArrayList<>();
		for (JsonNode node : root.path("list")) {
			// 접수일·접수번호가 이상한 한 건은 건너뛴다. 목록 전체를 실패로 두면 다음 실행도 같은 곳에서 멈춘다
			Optional<LocalDate> date = parseDate(node.path("rcept_dt").asString(""));
			String receiptNo = node.path("rcept_no").asString("");
			if (date.isPresent() && !receiptNo.isBlank()) {
				disclosures.add(new DartDisclosure(node.path("corp_code").asString(""),
					node.path("report_nm").asString(""), receiptNo, date.get()));
			}
		}
		return new DartListPage(disclosures, root.path("total_page").asInt());
	}

	/** 원문 Zip. 파일이 없는 공시({@code 014})는 비어 있다 */
	public static Optional<byte[]> documentZip(byte[] body) {
		if (isZip(body)) {
			return Optional.of(body);
		}
		String status = errorStatus(body);
		if ("014".equals(status)) {
			return Optional.empty();
		}
		if (!status.isEmpty()) {
			checkStatus(status, "원문");
		}
		// 상태 코드도 없는 응답(빈 본문·HTML)은 이 원문 하나가 읽히지 않는 것으로 본다
		throw new UpdateCallException(BatchErrorType.VALIDATION, "DART 원문 응답이 Zip이 아니다");
	}

	/** 고유번호 목록에서 종목코드가 있는 회사만 읽는다. 키는 그 종목코드(본주)다 */
	public static List<UpdateCompanyEntry> parseCorpCodes(byte[] body) {
		if (!isZip(body)) {
			checkStatus(errorStatus(body), "고유번호");
			throw new UpdateCallException(BatchErrorType.VALIDATION, "DART 고유번호 응답이 Zip이 아니다");
		}
		try (ZipInputStream zip = new ZipInputStream(new ByteArrayInputStream(body))) {
			if (zip.getNextEntry() == null) {
				throw new UpdateCallException(BatchErrorType.VALIDATION, "DART 고유번호 Zip이 비어 있다");
			}
			byte[] xml = zip.readNBytes(MAX_CORP_CODE_BYTES + 1);
			if (xml.length > MAX_CORP_CODE_BYTES) {
				throw new UpdateCallException(BatchErrorType.VALIDATION, "DART 고유번호 목록이 너무 크다");
			}
			return readCorpCodes(xml);
		} catch (IOException | XMLStreamException e) {
			throw new UpdateCallException(BatchErrorType.VALIDATION, "DART 고유번호 목록을 읽지 못했다");
		}
	}

	private static List<UpdateCompanyEntry> readCorpCodes(byte[] xml) throws XMLStreamException {
		XMLInputFactory factory = XMLInputFactory.newFactory();
		factory.setProperty(XMLInputFactory.SUPPORT_DTD, false);
		factory.setProperty(XMLConstants.ACCESS_EXTERNAL_DTD, "");
		factory.setProperty(XMLInputFactory.IS_SUPPORTING_EXTERNAL_ENTITIES, false);
		XMLStreamReader reader = factory.createXMLStreamReader(new ByteArrayInputStream(xml));
		List<UpdateCompanyEntry> entries = new ArrayList<>();
		String corpCode = null;
		String name = null;
		String stockCode = null;
		while (reader.hasNext()) {
			int event = reader.next();
			if (event == XMLStreamConstants.START_ELEMENT) {
				switch (reader.getLocalName()) {
					case "list" -> {
						corpCode = null;
						name = null;
						stockCode = null;
					}
					case "corp_code" -> corpCode = reader.getElementText().strip();
					case "corp_name" -> name = reader.getElementText().strip();
					case "stock_code" -> stockCode = reader.getElementText().strip();
					default -> {
						// 다른 칸은 쓰지 않는다
					}
				}
			} else if (event == XMLStreamConstants.END_ELEMENT && "list".equals(reader.getLocalName())
				&& stockCode != null && !stockCode.isEmpty() && corpCode != null) {
				entries.add(new UpdateCompanyEntry(CompanyMarket.KR, stockCode, corpCode, null,
					name == null || name.isEmpty() ? stockCode : name));
			}
		}
		return entries;
	}

	private static void checkStatus(String status, String what) {
		if ("000".equals(status)) {
			return;
		}
		BatchErrorType type = TRANSIENT.contains(status) ? BatchErrorType.TRANSIENT_CALL : BatchErrorType.AUTH_REQUEST;
		throw new UpdateCallException(type, "DART " + what + " 응답 상태 " + status);
	}

	private static String errorStatus(byte[] body) {
		Matcher matcher = STATUS.matcher(new String(body == null ? new byte[0] : body, StandardCharsets.UTF_8));
		return matcher.find() ? matcher.group(1) : "";
	}

	private static boolean isZip(byte[] body) {
		return body != null && body.length >= 2 && body[0] == 'P' && body[1] == 'K';
	}

	private static Optional<LocalDate> parseDate(String value) {
		try {
			return Optional.of(LocalDate.parse(value, BASIC_DATE));
		} catch (DateTimeParseException e) {
			return Optional.empty();
		}
	}
}
