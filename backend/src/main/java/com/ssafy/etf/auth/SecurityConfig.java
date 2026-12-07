package com.ssafy.etf.auth;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;

import com.ssafy.etf.global.exception.CommonErrorCode;

/**
 * 인증·인가 설정 (API 규약 9절, 인증 설계 06절).
 * 세션을 쓰지 않고, CSRF는 Refresh 쿠키의 SameSite=Strict로 막는다.
 * {@code /api/v1/members/me}와 그 하위 경로는 로그인해야 쓴다. 그 밖은 아직 공개다.
 */
@Configuration
public class SecurityConfig {

	@Bean
	SecurityFilterChain securityFilterChain(HttpSecurity http, ProblemResponseWriter problemWriter) {
		return http
			.csrf(csrf -> csrf.disable())
			.formLogin(form -> form.disable())
			.httpBasic(basic -> basic.disable())
			.logout(logout -> logout.disable())
			.requestCache(cache -> cache.disable())
			.sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
			.authorizeHttpRequests(auth -> auth
				.requestMatchers("/api/v1/members/me", "/api/v1/members/me/**").authenticated()
				.anyRequest().permitAll())
			.exceptionHandling(handling -> handling
				.authenticationEntryPoint((request, response, ex) -> problemWriter.write(request, response,
					CommonErrorCode.UNAUTHORIZED, "로그인이 필요합니다."))
				.accessDeniedHandler((request, response, ex) -> problemWriter.write(request, response,
					CommonErrorCode.FORBIDDEN, "권한이 없습니다.")))
			.build();
	}

	@Bean
	PasswordEncoder passwordEncoder() {
		return new BCryptPasswordEncoder();
	}
}
