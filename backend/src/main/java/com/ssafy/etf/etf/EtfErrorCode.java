package com.ssafy.etf.etf;

import org.springframework.http.HttpStatus;

import com.ssafy.etf.global.exception.ErrorCode;

/**
 * ETF 도메인 오류 코드 (API 규약 7절 도메인 오류 코드).
 */
public enum EtfErrorCode implements ErrorCode {
	ETF_NOT_FOUND(HttpStatus.NOT_FOUND),
	/** 목록 다음 페이지 요청의 기준일이 서버 기준일과 다름 (ADR 0013 보완) */
	ETF_LIST_BASE_DATE_CHANGED(HttpStatus.CONFLICT),
	/** 자연어 검색 후속 요청의 interpretationKey가 서버의 해석·임베딩 인덱스 버전과 다름 (MVP-L10, ADR 0036) */
	ETF_SEARCH_INTERPRETATION_CHANGED(HttpStatus.CONFLICT),
	/** 상장폐지 ETF에는 평가를 남기거나 취소할 수 없음 (MVP-D08) */
	ETF_DELISTED(HttpStatus.CONFLICT);

	private final HttpStatus status;

	EtfErrorCode(HttpStatus status) {
		this.status = status;
	}

	@Override
	public HttpStatus status() {
		return status;
	}
}
