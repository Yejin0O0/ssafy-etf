package com.ssafy.etf.global.health;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * @param status 서버 상태. 지금은 {@code UP}만 내려준다
 */
public record HealthResponse(@Schema(example = "UP") String status) {

	static final String UP = "UP";
}
