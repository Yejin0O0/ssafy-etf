package com.ssafy.etf.updates;

import java.time.Duration;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * ECOS 설정 (data-pipeline.md '호출 간격과 설정'). 키는 환경변수 {@code ECOS_API_KEY}로만 넣는다.
 *
 * @param apiKey 비어 있으면 부르지 않고 ③ 인증·요청 오류로 끝낸다
 */
@ConfigurationProperties("etf.updates.ecos")
public record EcosProperties(String baseUrl, String apiKey, Duration callInterval) {
}
