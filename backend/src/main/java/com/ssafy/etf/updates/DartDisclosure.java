package com.ssafy.etf.updates;

import java.time.LocalDate;

/**
 * 공시검색 결과 한 건.
 *
 * @param receiptNo 접수번호({@code rcept_no}). 소식의 출처 키다
 * @param receiptDate 접수일({@code rcept_dt}). DART 소식의 발표일이다
 */
public record DartDisclosure(String corpCode, String reportName, String receiptNo, LocalDate receiptDate) {
}
