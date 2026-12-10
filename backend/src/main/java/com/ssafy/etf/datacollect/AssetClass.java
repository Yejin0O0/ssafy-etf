package com.ssafy.etf.datacollect;

/**
 * 자산 유형 ({@code assetClass}). 코드는 ERD 7절 {@code asset_class}, 값은 {@code docs/data/classification.md}의 태그 어휘 표와 같다.
 */
public enum AssetClass {

	STOCK("주식"),
	BOND("채권"),
	COMMODITY("원자재"),
	REAL_ESTATE("부동산"),
	CURRENCY("통화"),
	MIXED("혼합"),
	OTHER("기타");

	/** ETFro {@code asset_path} 첫 칸에서 '혼합'으로 바꿔 읽는 값 */
	private static final String ETFRO_MIXED = "혼합자산";

	private final String label;

	AssetClass(String label) {
		this.label = label;
	}

	public String getLabel() {
		return label;
	}

	/**
	 * ETFro {@code asset_path} 첫 칸으로 자산 유형을 정한다. '혼합자산'은 혼합, 목록에 없는 값은 기타다.
	 */
	static AssetClass fromAssetPathHead(String head) {
		if (ETFRO_MIXED.equals(head)) {
			return MIXED;
		}
		for (AssetClass assetClass : values()) {
			if (assetClass.label.equals(head)) {
				return assetClass;
			}
		}
		return OTHER;
	}
}
