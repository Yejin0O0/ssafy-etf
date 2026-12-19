package com.ssafy.etf.updates;

/**
 * 전체 소식 한 줄의 종류 (UPD-04). 신규 상장·상장폐지는 주·유형별로 묶은 한 줄(WEEK_GROUP)이고, 나머지는 소식 한 건(UPDATE)이다.
 */
public enum UpdateMarketRowType {
	UPDATE,
	WEEK_GROUP
}
