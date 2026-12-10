package com.ssafy.etf.riskprofile;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;

@Tag(name = "risk-profile")
@RestController
public class RiskProfileQuestionController {

	private static final String DESCRIPTION = "요청마다 판정 문항과 그 선택지를 섞어 준다. '잘 모르겠다'(q03-3)는 맨 아래, "
		+ "보조 문항 q10·q11은 마지막이고 선택지를 섞지 않는다. FE는 받은 순서대로 보여 주고 한 시도 동안 다시 조회하지 않는다";

	private final RiskProfileQuestionService riskProfileQuestionService;

	public RiskProfileQuestionController(RiskProfileQuestionService riskProfileQuestionService) {
		this.riskProfileQuestionService = riskProfileQuestionService;
	}

	@Operation(operationId = "listRiskProfileQuestions", summary = "투자 성향 테스트 문항 조회", description = DESCRIPTION)
	@ApiResponse(responseCode = "200", description = "조회 성공")
	@GetMapping("/api/v1/risk-profiles/questions")
	public RiskProfileQuestionListResponse list() {
		return riskProfileQuestionService.list();
	}
}
