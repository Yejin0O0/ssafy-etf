package com.ssafy.etf.auth;

import java.time.Clock;

import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.core.annotation.Order;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.client.OAuth2AuthorizedClient;
import org.springframework.security.oauth2.client.registration.ClientRegistration;
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository;
import org.springframework.security.oauth2.client.registration.InMemoryClientRegistrationRepository;
import org.springframework.security.oauth2.client.web.OAuth2AuthorizedClientRepository;
import org.springframework.security.oauth2.core.AuthorizationGrantType;
import org.springframework.security.oauth2.core.ClientAuthenticationMethod;
import org.springframework.security.web.SecurityFilterChain;

import com.ssafy.etf.member.MemberService;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/**
 * 카카오 로그인 두 주소만 맡는 보안 설정 (인증 설계 04). 나머지 요청은 {@link SecurityConfig}가 맡는다.
 * Spring Security 기본 경로를 {@code /api/v1/auth} 아래로 옮겨 프록시의 {@code /api} 규칙을 그대로 쓴다.
 */
@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(KakaoProperties.class)
@Import({KakaoSignupCookie.class, KakaoLoginCookie.class})
public class KakaoLoginConfig {

	private static final String REGISTRATION_ID = "kakao";
	private static final String AUTHORIZATION_BASE = "/api/v1/auth/oauth2/authorization";
	private static final String CALLBACK = "/api/v1/auth/login/oauth2/code/*";

	@Bean
	ClientRegistrationRepository clientRegistrationRepository(KakaoProperties properties) {
		boolean hasSecret = !properties.clientSecret().isBlank();
		// 동의 항목(scope)은 요청하지 않는다. 회원번호만 받는다 (MVP-A01)
		ClientRegistration.Builder kakao = ClientRegistration.withRegistrationId(REGISTRATION_ID)
			.clientId(properties.clientId().isBlank() ? "kakao-client-id-not-set" : properties.clientId())
			.clientAuthenticationMethod(
				hasSecret ? ClientAuthenticationMethod.CLIENT_SECRET_POST : ClientAuthenticationMethod.NONE)
			.authorizationGrantType(AuthorizationGrantType.AUTHORIZATION_CODE)
			.redirectUri(properties.redirectUri())
			.authorizationUri(properties.authorizationUri())
			.tokenUri(properties.tokenUri())
			.userInfoUri(properties.userInfoUri())
			.userNameAttributeName("id");
		if (hasSecret) {
			kakao.clientSecret(properties.clientSecret());
		}
		return new InMemoryClientRegistrationRepository(kakao.build());
	}

	// 초기 적재 명령(Issue #225)은 웹 서버 없이 켜져 HttpSecurity가 없다. 요청 보안 체인은 서블릿 웹에서만 만든다
	@Bean
	@Order(1)
	@ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
	SecurityFilterChain kakaoLoginFilterChain(HttpSecurity http, ClientRegistrationRepository registrations,
		JwtProperties jwtProperties, Clock clock, MemberService memberService, KakaoLoginCookie loginCookie,
		KakaoSignupCookie signupCookie) throws Exception {
		KakaoLoginHandler handler = new KakaoLoginHandler(memberService, loginCookie, signupCookie);
		var stateRepository = new KakaoStateCookieRepository(jwtProperties, clock, registrations);
		http
			.securityMatcher(AUTHORIZATION_BASE + "/*", CALLBACK)
			.csrf(AbstractHttpConfigurer::disable)
			.logout(AbstractHttpConfigurer::disable)
			.requestCache(AbstractHttpConfigurer::disable)
			.sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
			.authorizeHttpRequests(auth -> auth.anyRequest().permitAll())
			.oauth2Login(oauth -> oauth
				.loginPage("/login")
				.authorizedClientRepository(discardKakaoTokens())
				.authorizationEndpoint(endpoint -> endpoint.baseUri(AUTHORIZATION_BASE)
					.authorizationRequestRepository(stateRepository))
				.redirectionEndpoint(endpoint -> endpoint.baseUri(CALLBACK))
				.successHandler(handler)
				.failureHandler(handler));
		return http.build();
	}

	/** 카카오 액세스 토큰은 회원 확인에만 쓰고 저장하지 않는다 (인증 설계 04). */
	private static OAuth2AuthorizedClientRepository discardKakaoTokens() {
		return new OAuth2AuthorizedClientRepository() {
			@Override
			public <T extends OAuth2AuthorizedClient> T loadAuthorizedClient(String clientRegistrationId,
				Authentication principal, HttpServletRequest request) {
				return null;
			}

			@Override
			public void saveAuthorizedClient(OAuth2AuthorizedClient authorizedClient, Authentication principal,
				HttpServletRequest request, HttpServletResponse response) {
				// 저장하지 않는다
			}

			@Override
			public void removeAuthorizedClient(String clientRegistrationId, Authentication principal,
				HttpServletRequest request, HttpServletResponse response) {
				// 저장한 것이 없다
			}
		};
	}
}
