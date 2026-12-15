package com.ssafy.etf.evaluation;

import static com.ssafy.etf.global.exception.ProblemResponse.*;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import com.ssafy.etf.auth.AuthenticatedMember;
import com.ssafy.etf.global.config.OpenApiConfig;
import com.ssafy.etf.global.exception.ProblemResponse;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;

@Tag(name = "evaluation")
@RestController
public class EtfRatingController {

	private static final String PATH = "/api/v1/etfs/{ticker}/rating";

	private final EtfRatingService ratingService;

	public EtfRatingController(EtfRatingService ratingService) {
		this.ratingService = ratingService;
	}

	// @formatter:off (설명과 오류 응답 명세가 한 줄 120자를 넘는다)
	@Operation(operationId = "getEtfRating", summary = "ETF 평가 결과 조회",
		description = "인증 선택이다(MVP-D09). 평가 수와 좋아요 수는 실제 평가에 시연용 예시 평가를 더한 값이고, "
			+ "내 평가(myRating)는 로그인했을 때만 채운다. 공개 상세 응답과 나눈 것은 회원별 값이 섞이면 공개 응답을 캐시할 수 없어서다")
	@ApiResponse(responseCode = "200", description = "조회 성공")
	@ApiResponse(responseCode = "401", description = "AUTH_TOKEN_EXPIRED, AUTH_TOKEN_INVALID(토큰을 보냈을 때만)",
		content = @Content(mediaType = MEDIA_TYPE, schema = @Schema(implementation = ProblemResponse.class)))
	@ApiResponse(responseCode = "404", description = "ETF_NOT_FOUND(없는 종목코드)",
		content = @Content(mediaType = MEDIA_TYPE, schema = @Schema(implementation = ProblemResponse.class)))
	// @formatter:on
	@GetMapping(PATH)
	public EtfRatingResponse get(
		@Parameter(hidden = true)
		@AuthenticationPrincipal
		AuthenticatedMember member,
		@Parameter(description = "종목코드 6자리", example = "005930")
		@PathVariable
		String ticker) {
		return ratingService.get(ticker, member == null ? null : member.memberId());
	}

	// @formatter:off (설명과 오류 응답 명세가 한 줄 120자를 넘는다)
	@Operation(operationId = "putEtfRating", summary = "ETF 평가 남기기",
		description = "회원 전용이다(MVP-D08). 원하는 최종 상태(LIKE·DISLIKE·NONE)를 보내는 멱등 요청이라 같은 요청을 다시 보내도 "
			+ "결과가 같다. NONE은 평가를 지운다. LIKE·DISLIKE는 보유 확인(holdingConfirmed=true)이 필요하다. "
			+ "상장폐지 ETF는 어떤 요청이든 거절하고 기존 평가는 그대로 둔다. 응답은 조회와 같다")
	@SecurityRequirement(name = OpenApiConfig.BEARER_AUTH)
	@ApiResponse(responseCode = "200", description = "반영 성공(같은 요청의 재전송도 성공)")
	@ApiResponse(responseCode = "400",
		description = "INVALID_INPUT(rating 누락, LIKE·DISLIKE에 holdingConfirmed 없음),"
			+ " MALFORMED_REQUEST(정해지지 않은 rating 값)",
		content = @Content(mediaType = MEDIA_TYPE, schema = @Schema(implementation = ProblemResponse.class)))
	@ApiResponse(responseCode = "401", description = "UNAUTHORIZED, AUTH_TOKEN_EXPIRED, AUTH_TOKEN_INVALID",
		content = @Content(mediaType = MEDIA_TYPE, schema = @Schema(implementation = ProblemResponse.class)))
	@ApiResponse(responseCode = "404", description = "ETF_NOT_FOUND, MEMBER_NOT_FOUND",
		content = @Content(mediaType = MEDIA_TYPE, schema = @Schema(implementation = ProblemResponse.class)))
	@ApiResponse(responseCode = "409", description = "ETF_DELISTED(상장폐지 ETF)",
		content = @Content(mediaType = MEDIA_TYPE, schema = @Schema(implementation = ProblemResponse.class)))
	// @formatter:on
	@PutMapping(PATH)
	public EtfRatingResponse put(
		@Parameter(hidden = true)
		@AuthenticationPrincipal
		AuthenticatedMember member,
		@Parameter(description = "종목코드 6자리", example = "005930")
		@PathVariable
		String ticker,
		@Valid
		@RequestBody
		EtfRatingRequest request) {
		request.requireHoldingConfirmationIfNeeded();
		return ratingService.put(member.memberId(), ticker, request.rating());
	}
}
