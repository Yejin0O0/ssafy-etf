package com.ssafy.etf.auth;

import com.ssafy.etf.member.NicknameAvailability;
import com.ssafy.etf.member.NicknameUnavailableReason;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * @param available 쓸 수 있으면 {@code true}
 * @param reason 쓸 수 없는 이유. 쓸 수 있으면 {@code null}
 */
public record NicknameAvailabilityResponse(
	boolean available,
	@Schema(nullable = true, description = "쓸 수 없는 이유. 쓸 수 있으면 null", example = "DUPLICATED") NicknameUnavailableReason reason) {

	static NicknameAvailabilityResponse from(NicknameAvailability availability) {
		return new NicknameAvailabilityResponse(availability.available(), availability.reason());
	}
}
