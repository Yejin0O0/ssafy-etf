package com.ssafy.etf.updates;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * 공개 직전에 준비 테이블과 공개 테이블을 비교해 읽은 ETF 자체 변화 행들 (data-pipeline.md 'ETF 소식 수집'). 칼럼 순서는
 * {@code EtfChangeMapper.xml}의 select와 같다.
 */
final class EtfChangeRows {

	private EtfChangeRows() {
		// 인스턴스를 만들지 않는다
	}

	/** 공개 테이블에도 있는 종목의 이름·KRX 지수명 이전(공개)·이후(준비) 값 */
	record Info(String ticker, String beforeName, String afterName, String beforeIndex, String afterIndex) {
	}

	/** 처음 공개되는 상장 종목 */
	record Listing(String ticker, String name, LocalDate listedDate) {
	}

	/** 이번 공개로 상장폐지가 되는 종목 */
	record Delisting(String ticker, String name, LocalDate detectedOn, LocalDate delistedOn) {
	}

	/** 공개 테이블에 없던 (종목코드, 지급기준일) 분배금. 이미 공개된 종목만 */
	record Distribution(String ticker, String name, LocalDate recordDate, LocalDate payDate,
		BigDecimal amountPerShare) {
	}

	/** 이번 공개에서 남긴 보수 변경 중 이전 값이 있는 것. 값은 {@code etf_fee_change}의 JSON 그대로다 */
	record FeeChange(String ticker, String name, String beforeValue, String afterValue) {
	}
}
