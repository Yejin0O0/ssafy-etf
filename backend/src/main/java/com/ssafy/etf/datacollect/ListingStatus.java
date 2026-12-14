package com.ssafy.etf.datacollect;

/**
 * 상장 상태({@code etf.listing_status}, ERD 7절). 상장·상장폐지 두 가지만 둔다(data-pipeline.md 신규 상장·상장폐지).
 */
public enum ListingStatus {
	LISTED,
	DELISTED
}
