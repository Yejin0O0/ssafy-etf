package com.ssafy.etf.datacollect;

import java.time.Duration;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * KRX Open API 설정. 인증키는 환경변수 {@code KRX_AUTH_KEY}로만 넣고 코드·로그·Git에 두지 않는다(local-db.md).
 *
 * @param baseUrl KRX Open API 주소
 * @param authKey 인증키. 비어 있으면 호출하지 않고 ③ 인증·요청 오류로 기록한다
 * @param retryBackoff ① 재시도의 첫 간격. 재시도마다 두 배로 늘린다
 */
@ConfigurationProperties("etf.krx")
public record KrxProperties(
	@DefaultValue("https://data-dbg.krx.co.kr") String baseUrl,
	@DefaultValue("") String authKey,
	@DefaultValue("1s") Duration retryBackoff) {

	@Override
	public String toString() {
		return "KrxProperties[baseUrl=" + baseUrl + ", retryBackoff=" + retryBackoff + "]";
	}
}
