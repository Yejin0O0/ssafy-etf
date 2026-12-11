package com.ssafy.etf.riskprofile;

import static io.swagger.v3.oas.annotations.media.Schema.RequiredMode.*;

import com.ssafy.etf.global.exception.BusinessException;
import com.ssafy.etf.global.exception.CommonErrorCode;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * 지표 이벤트 기록 요청 (MVP-T11). 종류마다 쓰는 값만 받아 남기고, 쓰지 않는 값은 버린다.
 */
public record RiskProfileEventRequest(
	@Schema(requiredMode = REQUIRED, description = TYPE, allowableValues = {
		"test_start", "result_reached",
		"share_click", "share_view", "candidate_click"}) @NotNull @Pattern(regexp = TYPES) String eventType,
	@Schema(nullable = true, description = ATTEMPT, example = EXAMPLE) @Pattern(regexp = UUID) String attemptId,
	@Schema(nullable = true, description = "진입 경로. test_start에 필수", allowableValues = {"home",
		"share"}) @Pattern(regexp = "home|share") String entryPath,
	@Schema(nullable = true, description = CHANNEL, example = "share") @Size(max = 20) String channel,
	@Schema(nullable = true, description = SHARE_CHANNEL, allowableValues = {"share",
		"copy"}) @Pattern(regexp = "share|copy") String shareChannel,
	@Schema(nullable = true, description = CODE, example = "000000") @Pattern(regexp = TICKER) String etfTicker) {

	private static final String TYPES = "test_start|result_reached|share_click|share_view|candidate_click";
	private static final String TYPE = "이벤트 종류: 테스트 시작, 결과 도달, 공유 클릭, 공유 화면 조회, ETF 후보 클릭";
	private static final String ATTEMPT = "시도 ID(UUID). test_start·result_reached에 필수";
	private static final String EXAMPLE = "6f1c2a4e-8b7d-4c3a-9e2f-1a2b3c4d5e6f";
	private static final String UUID = "^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$";
	private static final String CHANNEL = "유입 채널. 공유 링크의 ref(share·copy)를 그대로 보낸다. test_start·share_view에서 쓰고, "
		+ "그 밖의 값은 없음으로 남긴다(공유 화면 조회는 전체 집계에만 든다)";
	private static final String SHARE_CHANNEL = "공유 방식(공유창 share, 링크 복사 copy). share_click에 필수";
	private static final String CODE = "종목코드 6자리. candidate_click에 필수";
	private static final String TICKER = "^[0-9A-Z]{6}$";

	/**
	 * @throws BusinessException 종류에 필요한 값이 없으면 {@code INVALID_INPUT}
	 */
	RiskProfileEvent toEvent() {
		return switch (eventType) {
			case RiskProfileEvent.TEST_START -> RiskProfileEvent.testStart(required(attemptId, "attemptId"),
				required(entryPath, "entryPath"), knownChannel());
			case RiskProfileEvent.RESULT_REACHED -> RiskProfileEvent.resultReached(required(attemptId, "attemptId"));
			case RiskProfileEvent.SHARE_CLICK -> RiskProfileEvent.shareClick(required(shareChannel, "shareChannel"));
			case RiskProfileEvent.SHARE_VIEW -> RiskProfileEvent.shareView(knownChannel());
			case RiskProfileEvent.CANDIDATE_CLICK -> RiskProfileEvent.candidateClick(required(etfTicker, "etfTicker"));
			default -> throw new IllegalStateException("검증을 통과한 모르는 이벤트 종류: " + eventType);
		};
	}

	/** 링크의 ref가 빠졌거나 모르는 값이어도 이벤트는 남기고 유입 채널만 없음으로 둔다 (MVP-T08·T09 보충) */
	private String knownChannel() {
		return "share".equals(channel) || "copy".equals(channel) ? channel : null;
	}

	private String required(String value, String field) {
		if (value == null) {
			throw new BusinessException(CommonErrorCode.INVALID_INPUT, eventType + "에는 " + field + "가 필요합니다.");
		}
		return value;
	}
}
