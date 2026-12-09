package com.ssafy.etf.etf;

import java.math.BigDecimal;

/** 일반 목록 조회의 DB 행. */
public class EtfListRow {

	private String ticker;
	private String name;
	private String assetClass;
	private String region;
	private BigDecimal yieldMultiple;
	private Boolean shortTermCash;
	private Integer riskLevel;
	private String riskMissingReason;
	private BigDecimal totalFee;
	private Long netAssets;
	private Long closePrice;
	private BigDecimal changeRate;
	private Long tradeValue;
	private Boolean stale;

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

	public BigDecimal getYieldMultiple() {
		return yieldMultiple;
	}

	public void setYieldMultiple(BigDecimal yieldMultiple) {
		this.yieldMultiple = yieldMultiple;
	}

	public Boolean getShortTermCash() {
		return shortTermCash;
	}

	public void setShortTermCash(Boolean shortTermCash) {
		this.shortTermCash = shortTermCash;
	}

	public Integer getRiskLevel() {
		return riskLevel;
	}

	public void setRiskLevel(Integer riskLevel) {
		this.riskLevel = riskLevel;
	}

	public String getRiskMissingReason() {
		return riskMissingReason;
	}

	public void setRiskMissingReason(String riskMissingReason) {
		this.riskMissingReason = riskMissingReason;
	}

	public BigDecimal getTotalFee() {
		return totalFee;
	}

	public void setTotalFee(BigDecimal totalFee) {
		this.totalFee = totalFee;
	}

	public Long getNetAssets() {
		return netAssets;
	}

	public void setNetAssets(Long netAssets) {
		this.netAssets = netAssets;
	}

	public Long getClosePrice() {
		return closePrice;
	}

	public void setClosePrice(Long closePrice) {
		this.closePrice = closePrice;
	}

	public BigDecimal getChangeRate() {
		return changeRate;
	}

	public void setChangeRate(BigDecimal changeRate) {
		this.changeRate = changeRate;
	}

	public Long getTradeValue() {
		return tradeValue;
	}

	public void setTradeValue(Long tradeValue) {
		this.tradeValue = tradeValue;
	}

	public Boolean getStale() {
		return stale;
	}

	public void setStale(Boolean stale) {
		this.stale = stale;
	}
}
