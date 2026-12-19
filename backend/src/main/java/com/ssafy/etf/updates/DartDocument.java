package com.ssafy.etf.updates;

import java.time.LocalDate;
import java.util.Optional;

/**
 * DART 원문에서 읽은 것.
 *
 * @param excerpt 원문 발췌(최대 5,000자). 빈 원문이면 빈 문자열
 * @param originalFilingDate 정정 원문의 최초제출일. 없으면 비어 있다
 */
public record DartDocument(String excerpt, Optional<LocalDate> originalFilingDate) {
}
