package com.ssafy.etf.auth;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * 카카오 로그인 설정. 키는 환경변수 {@code KAKAO_CLIENT_ID}·{@code KAKAO_CLIENT_SECRET}으로만 넣는다 (인증 설계 06).
 * 주소 세 개는 테스트에서 가짜 서버로 바꾸려고 설정값으로 둔다.
 *
 * @param clientId REST API 키. 비어 있으면 서버는 뜨지만 카카오가 요청을 거절한다
 * @param clientSecret 카카오 앱에서 클라이언트 시크릿을 켰을 때의 값. 끄면 비워 둔다
 * @param redirectUri 카카오 앱에 등록한 Redirect URI
 */
@ConfigurationProperties("auth.kakao")
public record KakaoProperties(
	@DefaultValue("") String clientId,
	@DefaultValue("") String clientSecret,
	@DefaultValue("http://localhost:5173/api/v1/auth/login/oauth2/code/kakao") String redirectUri,
	@DefaultValue("https://kauth.kakao.com/oauth/authorize") String authorizationUri,
	@DefaultValue("https://kauth.kakao.com/oauth/token") String tokenUri,
	@DefaultValue("https://kapi.kakao.com/v2/user/me") String userInfoUri) {

	@Override
	public String toString() {
		return "KakaoProperties[redirectUri=" + redirectUri + "]";
	}
}
