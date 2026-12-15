package com.ssafy.etf.recommendation;

/**
 * 임베딩 입력 텍스트를 만들 원본 한 행. 대상 ETF마다 상위 10종목 스냅샷에서 현금·파생을 뺀 구성종목 한 행이고, 쓸 구성종목이 없으면
 * {@code holdingName}이 빈 한 행이다 (MVP-L09).
 *
 * @param holdingName 상위 10종목 스냅샷의 구성종목명
 * @param delisted 상장폐지 ETF인지. 상장폐지 ETF는 임베딩이 없고 지금 폐지 기간의 '생성 불가' 기록이 없는 종목만 나온다
 */
public record EtfEmbeddingSource(String ticker, String indexNameKrx, String indexNameEtfro, String holdingName,
	boolean delisted) {
}
