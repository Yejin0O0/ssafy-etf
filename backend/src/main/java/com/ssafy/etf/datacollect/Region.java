package com.ssafy.etf.datacollect;

/**
 * 투자 지역 ({@code region}). 코드는 ERD 7절 {@code region}, 값은 {@code docs/data/classification.md}의 태그 어휘 표와 같다.
 */
public enum Region {

	DOMESTIC("국내"),
	US("미국"),
	OTHER_OVERSEAS("기타 해외");

	private final String label;

	Region(String label) {
		this.label = label;
	}

	public String getLabel() {
		return label;
	}

	/**
	 * ETFro {@code market_path}로 투자 지역을 정한다. '국내'로 시작하면 국내, '미국'이 들어 있으면 미국, 나머지는 기타 해외다.
	 */
	static Region fromMarketPath(String marketPath) {
		if (marketPath.startsWith(DOMESTIC.label)) {
			return DOMESTIC;
		}
		if (marketPath.contains(US.label)) {
			return US;
		}
		return OTHER_OVERSEAS;
	}
}
