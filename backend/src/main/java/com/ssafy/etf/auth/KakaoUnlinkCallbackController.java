package com.ssafy.etf.auth;

import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;

@Tag(name = "auth")
@RestController
public class KakaoUnlinkCallbackController {
	private final KakaoUnlinkCallbackService service;

	public KakaoUnlinkCallbackController(KakaoUnlinkCallbackService service) {
		this.service = service;
	}

	@Operation(summary = "카카오 연결 끊기 알림", description = "카카오 개발자 콘솔의 연결 해제 웹훅 주소. 사용자가 카카오 쪽에서 우리 앱과의 "
		+ "연결을 끊으면 카카오 서버가 부른다. Authorization: KakaoAK <대표 어드민 키>가 맞으면 회원 탈퇴와 같이 지우고 "
		+ "카카오에 연결 끊기를 다시 요청하지 않는다. 카카오는 GET(쿼리)이나 POST(form)로 보낸다. "
		+ "없는 회원번호(이미 탈퇴함, 같은 알림 반복)여도 200이다.")
	@ApiResponse(responseCode = "200", description = "처리 완료(지울 회원이 없어도 200)")
	@ApiResponse(responseCode = "401", description = "UNAUTHORIZED(인증 헤더가 없거나 맞지 않음, 서버에 어드민 키 미설정)")
	@RequestMapping(path = "/api/v1/auth/kakao/unlink-callback", method = {RequestMethod.GET, RequestMethod.POST})
	public ResponseEntity<Void> unlinkCallback(
		@Parameter(hidden = true)
		@RequestHeader(name = HttpHeaders.AUTHORIZATION, required = false)
		String authorization,
		@Parameter(description = "카카오 회원번호")
		@RequestParam(name = "user_id", required = false)
		String userId) {
		service.handle(authorization, userId);
		return ResponseEntity.ok().build();
	}
}
