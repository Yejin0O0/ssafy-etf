package com.ssafy.etf.global.health;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;

/**
 * 서버가 요청을 받는지 확인한다. FE 프록시·타입 생성 연결 확인과 컨테이너 상태 확인에 쓴다.
 */
@Tag(name = "health")
@RestController
public class HealthController {

	@Operation(summary = "서버 상태 확인")
	@ApiResponse(responseCode = "200", description = "서버가 요청을 받는다")
	@GetMapping("/api/v1/health")
	public HealthResponse health() {
		return new HealthResponse(HealthResponse.UP);
	}
}
