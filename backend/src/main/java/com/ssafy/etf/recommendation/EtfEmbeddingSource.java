package com.ssafy.etf.recommendation;

/**
 * 임베딩 입력 텍스트를 만들 원본 한 행. 상장 ETF마다 현금·파생을 뺀 구성종목 한 행이고, 구성종목이 없으면 {@code holdingName}이 빈 한 행이다.
 *
 * @param holdingName 구성종목 한글명. 없으면 원래 이름
 */
public record EtfEmbeddingSource(String ticker, String indexNameKrx, String indexNameEtfro, String holdingName) {
}
