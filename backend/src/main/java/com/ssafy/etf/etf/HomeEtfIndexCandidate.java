package com.ssafy.etf.etf;

/** 홈 INDEX 대표 후보의 DB 행. */
public class HomeEtfIndexCandidate {

	private String ticker;
	private String name;
	private String assetClass;
	private String region;

	public String getTicker() {
		return ticker;
	}

	public void setTicker(String ticker) {
		this.ticker = ticker;
	}

	public String getName() {
		return name;
	}

	public void setName(String name) {
		this.name = name;
	}

	public String getAssetClass() {
		return assetClass;
	}

	public void setAssetClass(String assetClass) {
		this.assetClass = assetClass;
	}

	public String getRegion() {
		return region;
	}

	public void setRegion(String region) {
		this.region = region;
	}
}
