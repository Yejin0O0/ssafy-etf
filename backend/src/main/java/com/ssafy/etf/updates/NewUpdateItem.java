package com.ssafy.etf.updates;

import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * 새로 넣을 소식 원본 한 건({@code update_item}, ERD 9절). 대상 종류에 맞는 칼럼만 채운다. 기업 공시는 {@code companyId}, ETF 자체 변화는
 * {@code etfTicker}, 기준금리는 둘 다 비운다.
 *
 * @param publishedAt SEC 접수 시각(UTC). 그 밖의 출처는 {@code null}
 * @param companyId 기업 공시만 채운다
 * @param etfTicker ETF 자체 변화만 채운다
 * @param correctsItemId 이은 원 공시. 잇지 못했으면 {@code null}
 * @param payload 템플릿 값 JSON(ETF 자체 변화·기준금리). 기업 공시는 {@code null}
 */
public record NewUpdateItem(UpdateSource source, String sourceKey, UpdateType updateType, String title,
	LocalDate publishedDate, LocalDateTime publishedAt, String sourceUrl, UpdateTargetKind targetKind, Long companyId,
	String etfTicker, Long correctsItemId, boolean isCorrection, String payload, UpdateStatus status) {

	/** 기업 공시({@code target_kind} = {@code COMPANY}) */
	public NewUpdateItem(UpdateSource source, String sourceKey, UpdateType updateType, String title,
		LocalDate publishedDate, LocalDateTime publishedAt, String sourceUrl, long companyId, Long correctsItemId,
		boolean isCorrection, UpdateStatus status) {
		this(source, sourceKey, updateType, title, publishedDate, publishedAt, sourceUrl, UpdateTargetKind.COMPANY,
			companyId, null, correctsItemId, isCorrection, null, status);
	}
}
