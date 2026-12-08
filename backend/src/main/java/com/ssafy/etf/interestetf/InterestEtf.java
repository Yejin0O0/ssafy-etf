package com.ssafy.etf.interestetf;

import java.time.Instant;

/**
 * 회원이 찜한 ETF 하나와 찜한 시각.
 */
public record InterestEtf(String ticker, Instant addedAt) {
}
