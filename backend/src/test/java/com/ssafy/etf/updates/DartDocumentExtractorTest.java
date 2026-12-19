package com.ssafy.etf.updates;

import static org.assertj.core.api.Assertions.*;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * DART 원문 발췌 (data-pipeline.md '수집 범위와 이어 받기', Issue #346). 원문은 모두 가짜다.
 */
class DartDocumentExtractorTest {

	private static final String DART_XML = """
		<?xml version="1.0" encoding="utf-8"?>
		<DOCUMENT><DOCUMENT-NAME>주요사항보고서</DOCUMENT-NAME>
		<BODY><P>정정신고(보고)</P>
		<TABLE><TR><TD>정정대상 공시서류의 최초제출일</TD><TD>2026-11-03</TD></TR></TABLE>
		<P>가짜회사 주요사항보고서 머리말</P>
		<TABLE>
		<TR><TD>1. 신주의 종류와 수</TD><TD>보통주식 (주)</TD><TE>-</TE></TR>
		<TR><TD></TD><TD>기타주식 (주)</TD><TE>1,000,000</TE></TR>
		<TR><TD>2. 1주당 액면가액 (원)</TD><TE>500</TE></TR>
		</TABLE>
		<P>【 특정인에 대한 대상자별 사채발행내역 】</P>
		<P>뒤 내용</P>
		</BODY></DOCUMENT>
		""";

	@Test
	@DisplayName("주요사항보고서는 첫 '1.' 항목부터 첫 '【' 소제목 전까지를 표 칸 구분자와 함께 발췌한다")
	void extractsDecisionTable() {
		DartDocument document = DartDocumentExtractor.extract(zip(DART_XML, StandardCharsets.UTF_8));

		assertThat(document.excerpt()).isEqualTo("""
			1. 신주의 종류와 수 | 보통주식 (주) | -
			- | 기타주식 (주) | 1,000,000
			2. 1주당 액면가액 (원) | 500""");
	}

	@Test
	@DisplayName("정정 원문의 최초제출일을 읽는다. 거래소공시의 '정정관련 공시서류제출일'도 읽는다")
	void readsOriginalFilingDate() {
		assertThat(DartDocumentExtractor.extract(zip(DART_XML, StandardCharsets.UTF_8)).originalFilingDate())
			.contains(LocalDate.of(2026, 11, 3));

		String html = "<html><body><table><tr><td>정정관련 공시서류제출일</td><td>2026.10.30</td></tr></table>"
			+ "<p>본문</p></body></html>";
		assertThat(DartDocumentExtractor.extract(zip(html, StandardCharsets.UTF_8)).originalFilingDate())
			.contains(LocalDate.of(2026, 10, 30));
	}

	@Test
	@DisplayName("최초제출일 칸이 비어 있으면 다음 항목의 날짜를 읽지 않는다")
	void doesNotReadNextItemDate() {
		String html = "<html><body><table><tr><td>정정대상 공시서류의 최초제출일</td><td></td></tr>"
			+ "<tr><td>정정일</td><td>2026-12-18</td></tr></table></body></html>";

		assertThat(DartDocumentExtractor.extract(zip(html, StandardCharsets.UTF_8)).originalFilingDate()).isEmpty();
	}

	@Test
	@DisplayName("항목 이름과 날짜 사이에 줄이 바뀌어도 최초제출일을 읽는다")
	void readsOriginalFilingDateOnNextLine() {
		String html = "<html><body><p>정정대상 공시서류의 최초제출일</p><p>2026-12-15</p></body></html>";

		assertThat(DartDocumentExtractor.extract(zip(html, StandardCharsets.UTF_8)).originalFilingDate())
			.contains(LocalDate.of(2026, 12, 15));
	}

	@Test
	@DisplayName("최초제출일이 없는 원문(첨부추가 등)은 날짜가 비어 있다")
	void noOriginalFilingDate() {
		String html = "<html><body><p>주요사항보고서 제출일 현재 가짜회사의 최대주주는</p></body></html>";

		assertThat(DartDocumentExtractor.extract(zip(html, StandardCharsets.UTF_8)).originalFilingDate()).isEmpty();
	}

	@Test
	@DisplayName("거래소공시 HTML은 charset 선언과 달리 UTF-8이면 UTF-8로, 아니면 CP949로 읽는다")
	void decodesUtf8ThenCp949() {
		String html = "<html><head><meta charset=\"euc-kr\"></head><body><p>매출액 | 100</p></body></html>";

		assertThat(DartDocumentExtractor.extract(zip(html, StandardCharsets.UTF_8)).excerpt()).isEqualTo(
			"매출액 | 100");
		assertThat(DartDocumentExtractor.extract(zip(html, Charset.forName("MS949"))).excerpt()).isEqualTo(
			"매출액 | 100");
	}

	@Test
	@DisplayName("발췌는 5,000자에서 자른다")
	void truncatesAt5000() {
		String html = "<html><body><p>" + "가".repeat(6000) + "</p></body></html>";

		assertThat(DartDocumentExtractor.extract(zip(html, StandardCharsets.UTF_8)).excerpt()).hasSize(5000);
	}

	@Test
	@DisplayName("스크립트·스타일은 빼고 HTML 엔터티를 풀어 쓴다")
	void dropsScriptAndUnescapes() {
		String html = "<html><head><style>p{}</style><script>var a=1;</script></head>"
			+ "<body><p>A&amp;B&nbsp;&lt;C&gt; &#49;</p></body></html>";

		assertThat(DartDocumentExtractor.extract(zip(html, StandardCharsets.UTF_8)).excerpt()).isEqualTo(
			"A&B <C> 1");
	}

	static byte[] zip(String content, Charset charset) {
		try (ByteArrayOutputStream out = new ByteArrayOutputStream();
			ZipOutputStream zip = new ZipOutputStream(out)) {
			zip.putNextEntry(new ZipEntry("20261201000001.xml"));
			zip.write(content.getBytes(charset));
			zip.closeEntry();
			zip.finish();
			return out.toByteArray();
		} catch (IOException e) {
			throw new IllegalStateException(e);
		}
	}
}
