package com.ssafy.etf.updates;

import java.time.LocalDate;
import java.time.OffsetDateTime;

import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.media.Schema.RequiredMode;

/**
 * 소식 상세 (UPD-05). 상단 카드도 같은 모양이다(UPD-02). 근거 펼치기에는 근거문장만 주고 원문 발췌는 담지 않는다.
 */
// @formatter:off (필드 명세가 한 줄 120자를 넘는다)
public record UpdateDetailResponse(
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
	@Schema(requiredMode = RequiredMode.REQUIRED,
		description = "원문 링크. ETF 자체 변화는 서비스의 ETF 상세 경로")
	String sourceUrl,
	@Schema(requiredMode = RequiredMode.REQUIRED,
		description = "정정 공시인지('정정' 표시)")
	boolean isCorrection,
	@Schema(requiredMode = RequiredMode.REQUIRED, nullable = true,
		description = "이 소식을 정정한 최신 정정본 ID. 정정되지 않았으면 null")
	Long correctedBy,
	@Schema(requiredMode = RequiredMode.REQUIRED,
		description = "해설에 실패해 기본 문구를 보이는지")
	boolean fallback,
	@Schema(requiredMode = RequiredMode.REQUIRED,
		description = "보관 기간(발표일에서 90일)이 지났는지. 지났으면 해설·관련 ETF 정보·다음 행동이 없다")
	boolean expired,
	@Schema(requiredMode = RequiredMode.REQUIRED, nullable = true,
		description = "해설. 기본 문구·보관 기간 지남이면 null")
	UpdateExplanationResponse explanation,
	@Schema(requiredMode = RequiredMode.REQUIRED, nullable = true,
		description = "관련 ETF 정보. 기준금리·보관 기간 지남은 null")
	RelatedEtfInfoResponse relatedEtfInfo,
	@Schema(requiredMode = RequiredMode.REQUIRED, nullable = true,
		description = "다음 행동. 담은 ETF 수 0인 기업 공시·기본 문구·보관 기간 지남은 null")
	UpdateNextActionResponse nextAction) {
// @formatter:on
}
