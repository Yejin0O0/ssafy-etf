package com.ssafy.etf.evaluation;

import java.util.List;
import java.util.Map;

import com.ssafy.etf.global.exception.BusinessException;
import com.ssafy.etf.global.exception.CommonErrorCode;
import com.ssafy.etf.global.exception.FieldErrorResponse;

import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.media.Schema.RequiredMode;
import jakarta.validation.constraints.NotNull;

/**
 * ETF 평가 요청 (MVP-D08). 원하는 최종 상태를 보낸다. 같은 요청을 다시 보내도 결과가 같다.
 *
 * @param rating 원하는 최종 상태. {@code NONE}이면 평가를 지운다
 * @param holdingConfirmed '이 ETF를 보유해 봤어요' 체크. 본인 응답이라 검증하지 않는다. {@code LIKE}·{@code DISLIKE}는 true여야
 *        하고 {@code NONE}은 보내지 않아도 된다
 */
public record EtfRatingRequest(
	@Schema(requiredMode = RequiredMode.REQUIRED, description = "원하는 최종 상태") @NotNull EtfRatingChoice rating,
	@Schema(requiredMode = RequiredMode.NOT_REQUIRED, description = "보유 확인. 좋아요·별로예요는 true") Boolean holdingConfirmed) {

	private static final String FIELD = "holdingConfirmed";

	/**
	 * 좋아요·별로예요인데 보유 확인이 없으면 거절한다.
	 *
	 * @throws BusinessException {@code INVALID_INPUT}({@code holdingConfirmed}·{@code REQUIRED})
	 */
	void requireHoldingConfirmationIfNeeded() {
		if (rating.needsHoldingConfirmation() && !Boolean.TRUE.equals(holdingConfirmed)) {
			throw new BusinessException(CommonErrorCode.INVALID_INPUT, "좋아요·별로예요는 보유 확인이 필요합니다.",
				Map.of(BusinessException.ERRORS, List.of(
					new FieldErrorResponse(FIELD, "REQUIRED", "LIKE·DISLIKE는 holdingConfirmed가 true여야 합니다."))));
		}
	}
}
