package com.ssafy.etf.auth;

import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpMethod;
import org.springframework.security.authorization.AuthorizationDecision;
import org.springframework.security.authorization.AuthorizationManager;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.access.intercept.RequestAuthorizationContext;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;

import com.ssafy.etf.global.exception.CommonErrorCode;
import com.ssafy.etf.global.exception.ErrorCode;

/**
 * 세션 없는 JWT 인증 (인증 설계 02·06, API 규약 9절).
 * <ul>
 *   <li>인증 필수: {@code /api/v1/members/me}와 그 하위 전체</li>
 *   <li>인증 필수: 게시글 작성 {@code POST /api/v1/posts}, 게시글 수정 {@code PATCH /api/v1/posts/{postId}},
 *       댓글 작성 {@code POST /api/v1/posts/{postId}/comments}</li>
 *   <li>인증 필수: 댓글 수정 {@code PATCH /api/v1/posts/{postId}/comments/{commentId}}</li>
 *   <li>인증 필수: 게시글 삭제 {@code DELETE /api/v1/posts/{postId}}</li>
 *   <li>인증 필수: 댓글 삭제 {@code DELETE /api/v1/posts/{postId}/comments/{commentId}}</li>
 *   <li>인증 필수: 팔로우·언팔로우 {@code PUT·DELETE /api/v1/members/{memberId}/follow}</li>
 *   <li>인증 선택: 회원 페이지 조회 {@code GET /api/v1/members/{memberId}}, 게시글 상세
 *       {@code GET /api/v1/posts/{postId}}, 댓글 목록 {@code GET /api/v1/posts/{postId}/comments}. 토큰이 없으면
 *       비회원으로 처리하고, 토큰이 있는데 만료·무효면 그 오류 코드로 401을 준다</li>
 *   <li>인증 선택: 투자성향 테스트 제출 {@code POST /api/v1/risk-profiles/results}</li>
 *   <li>인증 선택: AI 추천 카드 조회 {@code GET /api/v1/etf-recommendations}</li>
 *   <li>인증 필수: ETF 평가 남기기 {@code PUT /api/v1/etfs/{ticker}/rating}</li>
 *   <li>인증 선택: ETF 평가 결과 조회 {@code GET /api/v1/etfs/{ticker}/rating}. 내 평가가 로그인에 따라 달라진다</li>
 *   <li>인증 선택: ETF 소식 {@code GET /api/v1/updates}, 소식 상세 {@code GET /api/v1/updates/{updateId}}. 내 관심 ETF 소식과
 *       관련 ETF 정보가 로그인에 따라 달라진다</li>
 *   <li>공개: 테스트 결과 유형 기반 후보 {@code GET /api/v1/etf-recommendations/test-result}. 보낸 결과 값으로만 고르고 토큰을 읽지
 *       않는다. 위 AI 추천 카드 규칙은 이 경로에 걸리지 않는다</li>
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
	private static final String MEMBER_PAGE_PATH = "/api/v1/members/*";
	private static final String POSTS_PATH = "/api/v1/posts";
	private static final String POST_DETAIL_PATH = "/api/v1/posts/*";
	private static final String COMMENT_LIST_PATH = "/api/v1/posts/*/comments";
	private static final String COMMENT_PATH = "/api/v1/posts/*/comments/*";
	private static final String RISK_PROFILE_RESULT_PATH = "/api/v1/risk-profiles/results";
	private static final String AI_RECOMMENDATION_CARD_PATH = "/api/v1/etf-recommendations";
	private static final String ETF_RATING_PATH = "/api/v1/etfs/*/rating";
	private static final String UPDATES_PATH = "/api/v1/updates";
	private static final String UPDATE_DETAIL_PATH = "/api/v1/updates/*";

	// 초기 적재 명령(Issue #225)은 웹 서버 없이 켜져 HttpSecurity가 없다. 요청 보안 체인은 서블릿 웹에서만 만든다
	@Bean
	@ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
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
				// 커뮤니티 팔로잉 탭은 회원 전용(MVP-C20). MVC가 HEAD도 GET 핸들러로 보내므로 메서드를 가리지 않는다
				.requestMatchers("/api/v1/posts/following").authenticated()
				// 게시글 작성은 회원 전용(MVP-C03)
				.requestMatchers(HttpMethod.POST, POSTS_PATH).authenticated()
				// 댓글 작성은 회원 전용(MVP-C07)
				.requestMatchers(HttpMethod.POST, COMMENT_LIST_PATH).authenticated()

				// 게시글 수정은 회원(작성자 본인) 전용(MVP-C04). 본인 확인은 서비스가 한다
				.requestMatchers(HttpMethod.PATCH, POST_DETAIL_PATH).authenticated()
				// 댓글 수정은 회원(작성자 본인) 전용(MVP-C08). 본인 확인은 서비스가 한다
				.requestMatchers(HttpMethod.PATCH, COMMENT_PATH).authenticated()

				// 게시글 삭제는 회원 전용(MVP-C05). 본인 확인은 서비스에서 한다
				.requestMatchers(HttpMethod.DELETE, POST_DETAIL_PATH).authenticated()
				// 댓글 삭제는 회원 전용(MVP-C09). 본인 확인은 서비스에서 한다
				.requestMatchers(HttpMethod.DELETE, COMMENT_PATH).authenticated()
				// 회원 페이지 조회는 인증 선택(API 규약 9절). members/me 규칙이 먼저 걸린다
				.requestMatchers(HttpMethod.GET, MEMBER_PAGE_PATH).access(optionalAuthentication())
				// 게시글 상세·댓글 목록은 isOwner가 로그인에 따라 달라져 인증 선택이다. 팔로잉 탭 규칙이 먼저 걸린다
				.requestMatchers(HttpMethod.GET, POST_DETAIL_PATH, COMMENT_LIST_PATH).access(optionalAuthentication())
				// 투자성향 테스트 제출은 비회원도 하고, 회원이면 결과를 저장해 인증 선택이다(MVP-T04·T12)
				.requestMatchers(HttpMethod.POST, RISK_PROFILE_RESULT_PATH).access(optionalAuthentication())
				// AI 추천 카드는 회원이면 계정의 추천 요소를 읽어 인증 선택이다(MVP-L03, API 규약 9절)
				.requestMatchers(HttpMethod.GET, AI_RECOMMENDATION_CARD_PATH).access(optionalAuthentication())
				// ETF 평가는 회원 전용(MVP-D08). 결과 조회는 내 평가가 로그인에 따라 달라 인증 선택이다(MVP-D09)
				.requestMatchers(HttpMethod.PUT, ETF_RATING_PATH).authenticated()
				.requestMatchers(HttpMethod.GET, ETF_RATING_PATH).access(optionalAuthentication())
				// ETF 소식은 내 관심 ETF 소식과 관련 ETF 정보가 로그인에 따라 달라 인증 선택이다(UPD-01~05, API 규약 9절)
				.requestMatchers(HttpMethod.GET, UPDATES_PATH, UPDATE_DETAIL_PATH).access(optionalAuthentication())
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

	/** 토큰이 없으면 통과시키고, 보낸 토큰이 만료·무효였으면 막아 진입점이 그 오류 코드로 401을 주게 한다. */
	private static AuthorizationManager<RequestAuthorizationContext> optionalAuthentication() {
		return (authentication, context) -> new AuthorizationDecision(
			context.getRequest().getAttribute(AccessTokenAuthenticationFilter.AUTH_ERROR_ATTRIBUTE) == null);
	}
}
