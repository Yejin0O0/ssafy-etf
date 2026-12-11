package com.ssafy.etf.auth;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * 카카오 로그인·연결 끊기 설정. 키는 환경변수 {@code KAKAO_CLIENT_ID}·{@code KAKAO_CLIENT_SECRET}·{@code KAKAO_ADMIN_KEY}로만
 * 넣는다 (인증 설계 06). 카카오 주소는 테스트에서 가짜 서버로 바꾸려고 설정값으로 둔다.
 *
 * @param clientId REST API 키. 비어 있으면 서버는 뜨지만 카카오가 요청을 거절한다
 * @param clientSecret 카카오 앱에서 클라이언트 시크릿을 켰을 때의 값. 끄면 비워 둔다
 * @param redirectUri 카카오 앱에 등록한 Redirect URI
 * @param adminKey 대표 어드민 키. 탈퇴할 때 연결 끊기를 요청하고, 연결 끊기 알림의 인증 헤더와 비교한다. 비어 있으면 연결 끊기는
 *        요청하지 않고 실패로 기록하며, 알림은 모두 거절한다 (MVP-A06)
 */
@ConfigurationProperties("auth.kakao")
public record KakaoProperties(
	@DefaultValue("") String clientId,
	@DefaultValue("") String clientSecret,
	@DefaultValue("http://localhost:5173/api/v1/auth/login/oauth2/code/kakao") String redirectUri,
	@DefaultValue("https://kauth.kakao.com/oauth/authorize") String authorizationUri,
	@DefaultValue("https://kauth.kakao.com/oauth/token") String tokenUri,
	@DefaultValue("https://kapi.kakao.com/v2/user/me") String userInfoUri,
	@DefaultValue("") String adminKey,
	@DefaultValue("https://kapi.kakao.com/v1/user/unlink") String unlinkUri) {

	@Override
	public String toString() {
		return "KakaoProperties[redirectUri=" + redirectUri + "]";
	}
}
