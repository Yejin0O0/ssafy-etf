package com.ssafy.etf.updates;

import java.time.LocalDate;
import java.time.OffsetDateTime;

import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.media.Schema.RequiredMode;

/**
 * 목록(내 관심 ETF 소식, 전체 소식)의 소식 한 건 (UPD-03·UPD-04).
 */
// @formatter:off (필드 명세가 한 줄 120자를 넘는다)
public record UpdateListItemResponse(
	@Schema(requiredMode = RequiredMode.REQUIRED,
		description = "소식 ID")
	long id,
	@Schema(requiredMode = RequiredMode.REQUIRED,
		description = "출처. 출처 문구는 FE가 이 값으로 고른다")
	UpdateSource source,
	@Schema(requiredMode = RequiredMode.REQUIRED,
		description = "소식 유형")
	UpdateType updateType,
	@Schema(requiredMode = RequiredMode.REQUIRED,
		description = "화면용 제목. 기업 공시는 회사명과 유형 이름으로 만든다")
	String title,
	@Schema(requiredMode = RequiredMode.REQUIRED,
		description = "발표일(한국 날짜)")
	LocalDate publishedDate,
	@Schema(requiredMode = RequiredMode.REQUIRED, nullable = true,
		description = "발표 시각(+09:00). SEC만 있고 다른 출처는 null")
	OffsetDateTime publishedAt,
	@Schema(requiredMode = RequiredMode.REQUIRED,
		description = "AI 정리 배지를 붙이는지. LLM 해설이 있을 때만 true")
	boolean aiExplained,
	@Schema(requiredMode = RequiredMode.REQUIRED, nullable = true,
		description = "한줄요약. 해설이 없으면(기본 문구) null")
	String summary,
	@Schema(requiredMode = RequiredMode.REQUIRED,
		description = "정정 공시인지('정정' 표시)")
	boolean isCorrection,
	@Schema(requiredMode = RequiredMode.REQUIRED, nullable = true,
		description = "관련 ETF 정보. 기준금리는 null")
	RelatedEtfInfoResponse relatedEtfInfo) {
// @formatter:on
}
