package com.ssafy.etf.updates;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import com.ssafy.etf.datacollect.Sleeper;

/**
 * 기준금리 수집 설정 (Issue #350). ECOS 호출 간격과 재시도를 따로 둔다. 재시도 첫 간격은 다른 소식 출처와 같다.
 */
@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(EcosProperties.class)
public class BokRateConfig {

	public static final String ECOS_CALLER = "ecosCaller";

	@Bean(ECOS_CALLER)
	UpdateCaller ecosCaller(EcosProperties ecos, UpdateProperties properties, Sleeper sleeper) {
		return new UpdateCaller("ECOS", ecos.callInterval(), properties.retryBackoff(), sleeper);
	}
}
