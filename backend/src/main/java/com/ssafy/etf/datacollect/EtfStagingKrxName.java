package com.ssafy.etf.datacollect;

/**
 * 준비 테이블 한 종목의 KRX 이름. KRX 일별 수집이 바뀐 이름을 찾는 데 쓴다.
 */
public record EtfStagingKrxName(String ticker, String name, String indexNameKrx) {
}
