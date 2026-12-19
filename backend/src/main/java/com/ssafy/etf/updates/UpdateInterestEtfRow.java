package com.ssafy.etf.updates;

/**
 * 회원의 관심 ETF 하나. 관심 ETF로 담은 순(최근 순)으로 읽는다.
 *
 * @param listed 상장 중인지
 */
public record UpdateInterestEtfRow(String ticker, String name, boolean listed) {
}
