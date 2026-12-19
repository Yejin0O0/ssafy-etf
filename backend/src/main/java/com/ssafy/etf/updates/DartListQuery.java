package com.ssafy.etf.updates;

import java.time.LocalDate;

/**
 * 공시검색 요청 하나.
 *
 * @param disclosureType 공시유형({@code pblntf_ty}). 주요사항보고서는 B, 거래소공시는 I
 * @param corpCode 고유번호. 날짜별 수집은 {@code null}, 거슬러 받기는 그 기업
 * @param page 1부터 센다. 한 페이지는 100건이다
 */
public record DartListQuery(LocalDate from, LocalDate to, String disclosureType, String corpCode, int page) {
}
