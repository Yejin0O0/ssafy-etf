package com.ssafy.etf.updates;

import java.time.Duration;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * ETF 소식 출처 설정 (data-pipeline.md '호출 간격과 설정'). 키와 User-Agent 연락처는 환경변수로만 넣는다.
 *
 * @param retryBackoff ① 일시적 호출 실패 재시도의 첫 간격. 재시도마다 두 배로 늘린다
 */
@ConfigurationProperties("etf.updates")
public record UpdateProperties(Dart dart, Sec sec, Duration retryBackoff) {

	/**
	 * @param apiKey 비어 있으면 부르지 않고 ③ 인증·요청 오류로 끝낸다
	 */
	public record Dart(String baseUrl, String apiKey, Duration callInterval) {
	}

	/**
	 * @param dataBaseUrl submissions JSON 주소({@code data.sec.gov})
	 * @param wwwBaseUrl 티커 목록과 공시 파일 주소({@code www.sec.gov})
	 * @param userAgent 이름과 연락처. 비어 있으면 부르지 않고 ③ 인증·요청 오류로 끝낸다
	 */
	public record Sec(String dataBaseUrl, String wwwBaseUrl, String userAgent, Duration callInterval) {
	}
}
