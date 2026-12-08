package com.ssafy.etf.auth;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;

import com.ssafy.etf.global.exception.CommonErrorCode;
import com.ssafy.etf.global.exception.ErrorCode;

/**
 * 세션 없는 JWT 인증 (인증 설계 02·06, API 규약 9절).
 * <ul>
 *   <li>인증 필수: {@code /api/v1/members/me}와 그 하위 전체</li>
 *   <li>인증 필수: 팔로우·언팔로우 {@code PUT·DELETE /api/v1/members/{memberId}/follow}</li>
 *   <li>ADMIN만: {@code /api/v1/admin/**}</li>
 *   <li>그 밖은 공개. 다른 경로의 회원 전용 API는 그 기능을 만들 때 여기에 더한다</li>
 * </ul>
 * CSRF·CORS는 쓰지 않는다: Refresh 쿠키가 SameSite=Strict이고 같은 출처에서만 부른다(인증 설계 06).
 */
@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(JwtProperties.class)
@Import(ProblemResponseWriter.class)
public class SecurityConfig {

	private static final String FOLLOW_PATH = "/api/v1/members/*/follow";

	@Bean
	SecurityFilterChain securityFilterChain(HttpSecurity http, LoginTokenService loginTokenService,
		ProblemResponseWriter problemWriter) throws Exception {
		http
			.csrf(AbstractHttpConfigurer::disable)
			.httpBasic(AbstractHttpConfigurer::disable)
			.formLogin(AbstractHttpConfigurer::disable)
			.logout(AbstractHttpConfigurer::disable)
			.requestCache(AbstractHttpConfigurer::disable)
			.sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
			.authorizeHttpRequests(auth -> auth
				.requestMatchers("/api/v1/members/me", "/api/v1/members/me/**").authenticated()
				// 팔로우·언팔로우는 회원 전용(MVP-C18)
				.requestMatchers(HttpMethod.PUT, FOLLOW_PATH).authenticated()
				.requestMatchers(HttpMethod.DELETE, FOLLOW_PATH).authenticated()
				.requestMatchers("/api/v1/admin/**").hasRole("ADMIN")
				.anyRequest().permitAll())
			.exceptionHandling(handling -> handling
				.authenticationEntryPoint((request, response, ex) -> {
					Object attribute = request.getAttribute(AccessTokenAuthenticationFilter.AUTH_ERROR_ATTRIBUTE);
					ErrorCode code = attribute instanceof AuthErrorCode authError ? authError
						: CommonErrorCode.UNAUTHORIZED;
					problemWriter.write(request, response, code, "인증이 필요합니다.");
				})
				.accessDeniedHandler((request, response, ex) -> problemWriter.write(request, response,
					CommonErrorCode.FORBIDDEN, "권한이 없습니다.")))
			.addFilterBefore(new AccessTokenAuthenticationFilter(loginTokenService, problemWriter),
				UsernamePasswordAuthenticationFilter.class);
		return http.build();
	}
}
