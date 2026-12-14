package com.ssafy.etf.datacollect;

import java.time.Duration;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * ETFro 종목 JSON 수집 설정 (data-pipeline.md 호출 간격). 인증이 없어 비밀 값이 없다.
 *
 * @param baseUrl ETFro 주소. {@code /etf/{코드}.json}을 붙여 부른다
 * @param callInterval 종목 호출 사이 간격. 시작값 200ms(2026-12-14 실측에서 전 종목 1회 호출에 호출 제한 없음)
 */
@ConfigurationProperties("etf.etfro")
public record EtfroProperties(
	@DefaultValue("https://etfro.com") String baseUrl,
	@DefaultValue("200ms") Duration callInterval) {
}
