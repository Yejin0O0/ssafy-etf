package com.ssafy.etf.etf;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;

@Tag(name = "etf")
@RestController
public class HomeEtfIndexController {

	private static final String DESCRIPTION = "KST 날짜로 홈 INDEX 6개를 고르고 각각의 순자산총액 1위 ETF를 담는다(ADR 0034). "
		+ "한 세트 안에서 같은 ETF는 앞 카드가 쓰고 뒤 카드는 다음 순위로 넘긴다. 대표가 없으면 ticker 등이 null이다";

	private final HomeEtfIndexService homeEtfIndexService;

	public HomeEtfIndexController(HomeEtfIndexService homeEtfIndexService) {
		this.homeEtfIndexService = homeEtfIndexService;
	}

	@Operation(operationId = "listHomeEtfIndex", summary = "홈 캐러셀 오늘의 INDEX 세트 조회", description = DESCRIPTION)
	@ApiResponse(responseCode = "200", description = "조회 성공. items는 항상 6장")
	@GetMapping("/api/v1/home/etf-index")
	public HomeEtfIndexResponse today() {
		return homeEtfIndexService.today();
	}
}
