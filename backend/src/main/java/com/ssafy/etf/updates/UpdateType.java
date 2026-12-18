package com.ssafy.etf.updates;

/**
 * 소식 유형({@code update_item.update_type}, ERD 9절).
 */
public enum UpdateType {
	/** DART 영업(잠정)실적 */
	EARNINGS,
	/** DART 유상증자 결정 */
	RIGHTS_OFFERING,
	/** DART 합병·분할 결정 */
	MERGER_SPLIT,
	/** DART 매매거래정지·상장폐지 */
	TRADING_HALT,
	/** SEC 8-K 2.02 */
	SEC_EARNINGS,
	/** SEC 8-K 2.01 */
	SEC_ACQUISITION,
	/** SEC 8-K 1.03 */
	SEC_BANKRUPTCY,
	FEE_CHANGE,
	INDEX_CHANGE,
	NAME_CHANGE,
	DISTRIBUTION,
	LISTING,
	DELISTING,
	BASE_RATE
}
