package com.ssafy.etf.auth;

import java.net.http.HttpClient;
import java.time.Duration;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

/**
 * 카카오 회원 탈퇴 때 카카오에 연결 끊기를 요청한다 (MVP-A06, 인증 설계 04). 어드민 키와 카카오 회원번호로 부른다.
 * 실패해도 예외를 던지지 않는다. 우리 쪽 삭제는 이미 끝났으므로 비밀 값 없이 실패만 기록한다.
 */
@Component
public class KakaoUnlinkClient {
	private static final Logger log = LoggerFactory.getLogger(KakaoUnlinkClient.class);
	private static final Duration CONNECT_TIMEOUT = Duration.ofSeconds(3);
	private static final Duration READ_TIMEOUT = Duration.ofSeconds(5);
	private static final String FAILURE = "카카오 연결 끊기 실패. 우리 쪽 삭제는 완료했다. memberId={}, kakaoUserId={}, {}";

	private final String adminKey;
	private final String unlinkUri;
	private final RestClient restClient;

	public KakaoUnlinkClient(KakaoProperties properties) {
		this.adminKey = properties.adminKey();
		this.unlinkUri = properties.unlinkUri();
		JdkClientHttpRequestFactory factory = new JdkClientHttpRequestFactory(
			HttpClient.newBuilder().connectTimeout(CONNECT_TIMEOUT).build());
		factory.setReadTimeout(READ_TIMEOUT);
		this.restClient = RestClient.builder().requestFactory(factory).build();
	}

	/**
	 * @param memberId 탈퇴한 회원 ID. 기록에만 쓴다
	 * @param kakaoUserId 카카오 회원번호
	 * @return 카카오가 연결 끊기를 받아들였으면 true
	 */
	public boolean unlink(long memberId, String kakaoUserId) {
		if (adminKey.isBlank()) {
			log.warn(FAILURE, memberId, kakaoUserId, "reason=KAKAO_ADMIN_KEY 미설정");
			return false;
		}
		MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
		form.add("target_id_type", "user_id");
		form.add("target_id", kakaoUserId);
		try {
			restClient.post().uri(unlinkUri)
				.header(HttpHeaders.AUTHORIZATION, "KakaoAK " + adminKey)
				.contentType(MediaType.APPLICATION_FORM_URLENCODED)
				.body(form)
				.retrieve()
				.toBodilessEntity();
			return true;
		} catch (RestClientResponseException ex) {
			// 응답 본문과 요청 헤더(어드민 키)는 남기지 않는다
			log.warn(FAILURE, memberId, kakaoUserId, "status=" + ex.getStatusCode().value());
		} catch (RuntimeException ex) {
			log.warn(FAILURE, memberId, kakaoUserId, "cause=" + ex.getClass().getSimpleName());
		}
		return false;
	}
}
