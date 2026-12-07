package com.ssafy.etf.auth;

import java.io.IOException;
import java.util.List;

import org.springframework.http.HttpHeaders;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

import com.ssafy.etf.global.exception.BusinessException;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/**
 * {@code Authorization: Bearer}의 Access 토큰으로 현재 회원을 정한다 (API 규약 9절).
 * 토큰이 틀리거나 만료됐으면 인증하지 않고 그 오류 코드를 요청에 남긴다. 인증이 필요한 API면
 * {@link SecurityConfig}의 진입점이 그 코드로 401을 준다. 공개 API(재발급 등)는 그대로 처리한다.
 */
class AccessTokenAuthenticationFilter extends OncePerRequestFilter {

	static final String AUTH_ERROR_ATTRIBUTE = AccessTokenAuthenticationFilter.class.getName() + ".AUTH_ERROR";
	private static final String BEARER_PREFIX = "Bearer ";

	private final LoginTokenService loginTokenService;

	AccessTokenAuthenticationFilter(LoginTokenService loginTokenService) {
		this.loginTokenService = loginTokenService;
	}

	@Override
	protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
		throws ServletException, IOException {
		String header = request.getHeader(HttpHeaders.AUTHORIZATION);
		if (header != null) {
			authenticate(request, header);
		}
		chain.doFilter(request, response);
	}

	private void authenticate(HttpServletRequest request, String header) {
		if (!header.startsWith(BEARER_PREFIX)) {
			request.setAttribute(AUTH_ERROR_ATTRIBUTE, AuthErrorCode.AUTH_TOKEN_INVALID);
			return;
		}
		try {
			AuthenticatedMember member = loginTokenService
				.authenticate(header.substring(BEARER_PREFIX.length()).strip());
			var authentication = UsernamePasswordAuthenticationToken.authenticated(member, null,
				List.of(new SimpleGrantedAuthority("ROLE_" + member.role().name())));
			SecurityContextHolder.getContext().setAuthentication(authentication);
		} catch (BusinessException ex) {
			if (!(ex.getErrorCode() instanceof AuthErrorCode code)) {
				throw ex;
			}
			// 실패 이유는 진입점이 응답 코드로 알린다. 토큰은 로그에 남기지 않는다
			request.setAttribute(AUTH_ERROR_ATTRIBUTE, code);
		}
	}
}
