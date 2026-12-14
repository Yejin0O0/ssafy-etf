package com.ssafy.etf.datacollect;

/**
 * 준비 테이블에 KRX 수집이 쓴 이름. 분류는 ETFro 종목명이 아니라 이 값으로 판정한다(field-mapping.md 테마 행).
 *
 * @param name 상품명(KRX {@code ISU_NM})
 * @param indexNameKrx KRX 기초지수명({@code IDX_IND_NM}). 없을 수 있다
 */
public record EtfStagingKrxNames(String name, String indexNameKrx) {
}
