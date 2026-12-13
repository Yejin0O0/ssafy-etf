package com.ssafy.etf.riskprofile;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;

/**
 * 결과 이전 요청 (MVP-T12 보충). 결과 값은 받지 않는다. 서버가 채점해 둔 임시 결과를 옮긴다.
 */
public record RiskProfileClaimRequest(
	@Schema(description = RESULT_ID, example = EXAMPLE) @NotNull @Pattern(regexp = UUID) String resultId,
	@Schema(nullable = true, description = VERSION, example = "3") @Positive Long expectedVersion) {

	private static final String RESULT_ID = "비회원 제출 때 받은 resultId";
	private static final String EXAMPLE = "6f1c2a4e-8b7d-4c3a-9e2f-1a2b3c4d5e6f";
	private static final String UUID = "^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$";
	private static final String VERSION = "저장 여부를 고르기 전에 확인한 계정 결과의 version. 계정 결과가 없었으면 null";
}
