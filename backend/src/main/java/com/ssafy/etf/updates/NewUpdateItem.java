package com.ssafy.etf.updates;

import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * 새로 넣을 소식 원본 한 건({@code update_item}). 기업 공시만 만든다(ETF 자체 변화·기준금리는 04 이슈).
 *
 * @param publishedAt SEC 접수 시각(UTC). DART는 {@code null}
 * @param correctsItemId 이은 원 공시. 잇지 못했으면 {@code null}
 */
public record NewUpdateItem(UpdateSource source, String sourceKey, UpdateType updateType, String title,
	LocalDate publishedDate, LocalDateTime publishedAt, String sourceUrl, long companyId, Long correctsItemId,
	boolean isCorrection, UpdateStatus status) {
}
