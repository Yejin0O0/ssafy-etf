package com.ssafy.etf.recommendation;

/**
 * AI 추천 카드에 붙일 구성종목 한 행. 현금·파생 행은 SQL이 뺀다 (MVP-L06).
 *
 * @param name 구성종목명. 한글명이 있으면 한글명이다
 */
record AiRecommendationCardHolding(String ticker, String name) {
}
