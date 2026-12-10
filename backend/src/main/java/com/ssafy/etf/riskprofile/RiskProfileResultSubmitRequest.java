package com.ssafy.etf.riskprofile;

import static io.swagger.v3.oas.annotations.media.Schema.RequiredMode.*;

import java.util.List;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

/**
 * 투자성향 테스트 제출 (MVP-T04·T10). 답의 빠짐·중복·선택지는 서버가 문항과 맞춰 본다.
 */
public record RiskProfileResultSubmitRequest(
	@Schema(description = ATTEMPT, example = EXAMPLE) @NotNull @Pattern(regexp = UUID) String attemptId,
	@Schema(requiredMode = REQUIRED, description = VERSION, example = "1") @NotNull @Positive Integer questionVersion,
	@Schema(description = "11문항의 답") @NotNull @Size(max = LIMIT) List<@NotNull @Valid RiskProfileAnswer> answers,
	@Schema(requiredMode = REQUIRED, description = "진입 경로", allowableValues = {
		"home", "share"}) @NotNull @Pattern(regexp = "home|share") String entryPath,
	@Schema(nullable = true, description = CHANNEL, allowableValues = {"share",
		"copy"}) @Pattern(regexp = "share|copy") String channel) {

	private static final String ATTEMPT = "시도 ID(UUID). 시작할 때마다 새로 만들고, 결과를 받지 못해 다시 보낼 때는 같은 값을 쓴다";
	private static final String EXAMPLE = "6f1c2a4e-8b7d-4c3a-9e2f-1a2b3c4d5e6f";
	private static final String UUID = "^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$";
	private static final String VERSION = "문항 조회에서 받은 문항 버전";
	private static final String CHANNEL = "유입 채널. 공유 링크의 ref, 없으면 생략";
	/** 지나치게 긴 목록만 먼저 막는다. 정확한 개수는 문항과 맞춰 validate가 본다 */
	private static final int LIMIT = 50;

	RiskProfileSubmission toSubmission() {
		return new RiskProfileSubmission(attemptId, questionVersion, answers, entryPath, channel);
	}
}
