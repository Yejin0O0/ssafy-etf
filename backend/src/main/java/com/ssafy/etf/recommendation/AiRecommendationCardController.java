package com.ssafy.etf.recommendation;

import static com.ssafy.etf.global.exception.ProblemResponse.*;

import java.util.List;
import java.util.Optional;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.ssafy.etf.auth.AuthenticatedMember;
import com.ssafy.etf.etf.EtfSearchResult;
import com.ssafy.etf.etf.EtfSearchService;
import com.ssafy.etf.etf.SearchConditionKey;
import com.ssafy.etf.etf.SearchKeyword;
import com.ssafy.etf.global.exception.ProblemResponse;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

@Tag(name = "recommendation")
@RestController
public class AiRecommendationCardController {

	private final AiRecommendationCardService cardService;
	private final EtfSearchService etfSearchService;

	public AiRecommendationCardController(AiRecommendationCardService cardService, EtfSearchService etfSearchService) {
		this.cardService = cardService;
		this.etfSearchService = etfSearchService;
	}

	// @formatter:off (설명과 오류 응답 명세가 한 줄 120자를 넘는다)
	@Operation(operationId = "getAiRecommendationCard", summary = "AI 추천 카드 조회",
		description = "추천 점수 상위 최대 3개(MVP-L03~L06). 인증 선택이다. 회원은 계정의 테스트 결과와 관심 ETF를 쓰고 "
			+ "비회원 입력은 무시한다. 비회원은 같은 탭의 테스트 결과 세 값을 보내고, 결과가 없으면 세 값을 모두 빼고 보낸다. "
			+ "검색 중이면 일반 목록과 같은 q·drop·interpretationKey로 좁힌 ETF 안에서 고른다(종목 검색, 0개면 자연어 검색, "
			+ "MVP-L10). 입력과 검색어는 저장하지 않는다")
	@ApiResponse(responseCode = "200", description = "조회 성공")
	@ApiResponse(responseCode = "400",
		description = "INVALID_INPUT(비회원 입력이 일부만 있거나 허용되지 않은 값, 빈 문자열 포함. 검색어가 50자를 넘으면 q·TOO_LONG)",
		content = @Content(mediaType = MEDIA_TYPE, schema = @Schema(implementation = ProblemResponse.class)))
	@ApiResponse(responseCode = "401", description = "AUTH_TOKEN_EXPIRED, AUTH_TOKEN_INVALID(토큰을 보냈을 때만)",
		content = @Content(mediaType = MEDIA_TYPE, schema = @Schema(implementation = ProblemResponse.class)))
	@ApiResponse(responseCode = "409", description = "ETF_SEARCH_INTERPRETATION_CHANGED(interpretationKey가 서버의 해석과 다름)",
		content = @Content(mediaType = MEDIA_TYPE, schema = @Schema(implementation = ProblemResponse.class)))
	@ApiResponse(responseCode = "502", description = "EXTERNAL_SERVICE_ERROR(자연어 검색의 GMS 호출 실패·시간 초과)",
		content = @Content(mediaType = MEDIA_TYPE, schema = @Schema(implementation = ProblemResponse.class)))
	// @formatter:on
	@GetMapping("/api/v1/etf-recommendations")
	public AiRecommendationCardResponse get(
		@Parameter(hidden = true)
		@AuthenticationPrincipal
		AuthenticatedMember member,
		@Parameter(description = "비회원 테스트 결과의 유형 코드(예: S-M-I)")
		@RequestParam(required = false)
		String profileType,
		@Parameter(description = "비회원 테스트 결과의 투자 기간")
		@RequestParam(required = false)
		String investmentPeriod,
		@Parameter(description = "비회원 테스트 결과의 관심 분야")
		@RequestParam(required = false)
		String interestTopic,
		@Parameter(name = SearchKeyword.PARAM, description = "검색어. 검색 중 목록과 같은 규칙으로 정규화해 카드 후보를 좁힌다. "
			+ "앞뒤 공백을 뺀 50자 이하, 정규화해 비면 검색어 없음")
		@RequestParam(name = SearchKeyword.PARAM, required = false)
		String keyword,
		@Parameter(description = "일반 목록과 같은 자연어 검색의 해석 조건 중 뺄 것. 쉼표로 여럿")
		@RequestParam(required = false)
		List<@Pattern(regexp = SearchConditionKey.PARAM_PATTERN) String> drop,
		@Parameter(description = "같은 검색어의 일반 목록 응답 searchInterpretation.interpretationKey")
		@Size(max = 64)
		@RequestParam(required = false)
		String interpretationKey) {
		// 검색어 길이와 비회원 입력을 먼저 검증한다. 비회원 결과가 없으면 카드 후보를 고르지 않으므로 검색(GMS)을 부르지 않는다
		Optional<SearchKeyword> searchKeyword = SearchKeyword.from(keyword);
		if (member == null && !cardService.hasGuestProfile(profileType, investmentPeriod, interestTopic)) {
			return cardService.forGuest(profileType, investmentPeriod, interestTopic, null);
		}
		EtfSearchResult search = searchKeyword
			.map(present -> etfSearchService.search(present, SearchConditionKey.fromParams(drop), interpretationKey))
			.orElse(null);
		if (member != null) {
			return cardService.forMember(member.memberId(), search);
		}
		return cardService.forGuest(profileType, investmentPeriod, interestTopic, search);
	}

	// @formatter:off (설명과 오류 응답 명세가 한 줄 120자를 넘는다)
	@Operation(operationId = "getTestResultEtfCandidates", summary = "테스트 결과 유형 기반 후보 조회",
		description = "테스트 결과 페이지의 후보 최대 3개(MVP-T05·L06). 회원·비회원 모두 화면에 보이는 결과 세 값을 보내고, "
			+ "로그인 여부와 상관없이 그 값으로만 고른다. 관심 ETF와 유사도는 쓰지 않고 성향 점수순이다. 입력은 저장하지 않는다")
	@ApiResponse(responseCode = "200", description = "조회 성공")
	@ApiResponse(responseCode = "400", description = "INVALID_INPUT(값이 빠졌거나 허용되지 않은 값)",
		content = @Content(mediaType = MEDIA_TYPE, schema = @Schema(implementation = ProblemResponse.class)))
	// @formatter:on
	@GetMapping("/api/v1/etf-recommendations/test-result")
	public TestResultEtfCandidatesResponse getTestResultCandidates(
		@Parameter(description = "테스트 결과의 유형 코드(예: S-M-I)")
		@RequestParam
		String profileType,
		@Parameter(description = "테스트 결과의 투자 기간")
		@RequestParam
		String investmentPeriod,
		@Parameter(description = "테스트 결과의 관심 분야")
		@RequestParam
		String interestTopic) {
		return cardService.forTestResult(profileType, investmentPeriod, interestTopic);
	}
}
