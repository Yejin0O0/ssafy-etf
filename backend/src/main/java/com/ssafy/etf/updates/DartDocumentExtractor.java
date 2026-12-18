package com.ssafy.etf.updates;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.Charset;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.time.DateTimeException;
import java.time.LocalDate;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

import com.ssafy.etf.datacollect.BatchErrorType;

/**
 * DART 원문({@code document.xml}, Zip 안 파일 1개)에서 원문 발췌와 정정 원문의 최초제출일을 읽는다
 * (data-pipeline.md '수집 범위와 이어 받기', updates-sources.md 2절).
 * <ul>
 *   <li>주요사항보고서(DART XML)는 첫 {@code 1.} 항목부터 첫 {@code 【} 소제목 전까지, 거래소공시(HTML)는 본문 전체를 쓰고 5,000자에서 자른다.</li>
 *   <li>charset 선언과 달리 UTF-8인 문서가 있어 UTF-8로 먼저 읽고, 실패하면 CP949로 읽는다.</li>
 *   <li>최초제출일은 주요사항보고서의 '최초제출일', 거래소공시의 '정정관련 공시서류제출일' 뒤 날짜다.</li>
 * </ul>
 */
public final class DartDocumentExtractor {

	/** Zip 안 파일을 읽는 최대 크기. 실측 원문은 수백 KB다 */
	private static final int MAX_ENTRY_BYTES = 20 * 1024 * 1024;
	private static final Charset CP949 = Charset.forName("MS949");
	private static final Pattern FIRST_ITEM = Pattern.compile("(?m)^1\\.");
	private static final String SUBHEADING = "【";
	private static final String DART_XML_ROOT = "<DOCUMENT";
	private static final Pattern ORIGINAL_FILING_DATE = Pattern.compile(
		"(최초\\s*제출일|정정관련\\s*공시서류\\s*제출일)[^0-9\\n]{0,20}(\\d{4})\\s*[-.년/]\\s*(\\d{1,2})\\s*[-.월/]\\s*(\\d{1,2})");

	private DartDocumentExtractor() {
		// 인스턴스를 만들지 않는다
	}

	public static DartDocument extract(byte[] zip) {
		String markup = decode(firstEntry(zip));
		String text = SourceTextFormatter.toText(markup);
		// 주요사항보고서는 DART XML(<DOCUMENT>)이고 거래소공시는 HTML이다
		String body = markup.contains(DART_XML_ROOT) ? decisionTable(text) : text;
		return new DartDocument(SourceTextFormatter.truncate(body), originalFilingDate(text));
	}

	private static String decisionTable(String text) {
		Matcher first = FIRST_ITEM.matcher(text);
		int start = first.find() ? first.start() : 0;
		int end = text.indexOf(SUBHEADING, start);
		return text.substring(start, end < 0 ? text.length() : end).strip();
	}

	private static Optional<LocalDate> originalFilingDate(String text) {
		Matcher matcher = ORIGINAL_FILING_DATE.matcher(text);
		if (!matcher.find()) {
			return Optional.empty();
		}
		try {
			return Optional.of(LocalDate.of(Integer.parseInt(matcher.group(2)), Integer.parseInt(matcher.group(3)),
				Integer.parseInt(matcher.group(4))));
		} catch (DateTimeException e) {
			return Optional.empty();
		}
	}

	private static byte[] firstEntry(byte[] zip) {
		try (ZipInputStream in = new ZipInputStream(new ByteArrayInputStream(zip))) {
			ZipEntry entry = in.getNextEntry();
			if (entry == null) {
				throw new UpdateCallException(BatchErrorType.VALIDATION, "DART 원문 Zip이 비어 있다");
			}
			return readLimited(in);
		} catch (IOException e) {
			throw new UpdateCallException(BatchErrorType.VALIDATION, "DART 원문 Zip을 읽지 못했다");
		}
	}

	private static byte[] readLimited(InputStream in) throws IOException {
		byte[] bytes = in.readNBytes(MAX_ENTRY_BYTES + 1);
		if (bytes.length > MAX_ENTRY_BYTES) {
			throw new UpdateCallException(BatchErrorType.VALIDATION, "DART 원문이 너무 크다");
		}
		return bytes;
	}

	private static String decode(byte[] bytes) {
		try {
			return StandardCharsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT)
				.onUnmappableCharacter(CodingErrorAction.REPORT).decode(ByteBuffer.wrap(bytes)).toString();
		} catch (CharacterCodingException e) {
			return new String(bytes, CP949);
		}
	}
}
