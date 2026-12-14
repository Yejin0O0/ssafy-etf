package com.ssafy.etf.datacollect;

/**
 * 준비 테이블({@code etf_staging})에 종목 행이 없다. KRX 수집이 추가하지 않은 종목이라 행을 지어내지 않고 그 종목 처리를 실패시킨다. 배치 안에서만 나는
 * 오류라 API 오류 코드(`BusinessException`)를 두지 않는다.
 */
public class StagingRowMissingException extends IllegalStateException {

	private static final long serialVersionUID = 1L;

	public StagingRowMissingException(String ticker) {
		super("준비 테이블에 종목이 없다: " + ticker);
	}
}
