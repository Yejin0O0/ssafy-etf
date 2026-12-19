package com.ssafy.etf.updates;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * 소식 해설 설정 (data-pipeline.md '해설 ({@code UPDATE_EXPLAIN})'). 프롬프트·금지 표현 리소스를 서버를 켤 때 읽어, 파일이 없으면 바로 멈춘다.
 */
@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(UpdateExplainProperties.class)
public class UpdateExplainConfig {

	@Bean
	UpdateExplanationRules updateExplanationRules(UpdateExplainProperties properties) {
		return UpdateExplanationRules.load(properties.promptVersion());
	}

	@Bean
	UpdateExplanationChecker updateExplanationChecker(UpdateExplanationRules rules) {
		return new UpdateExplanationChecker(rules);
	}
}
