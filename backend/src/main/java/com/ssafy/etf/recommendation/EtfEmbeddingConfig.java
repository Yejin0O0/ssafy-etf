package com.ssafy.etf.recommendation;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Configuration;

/** 임베딩 API 설정을 읽는다 (ADR 0024). */
@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(EtfEmbeddingProperties.class)
public class EtfEmbeddingConfig {
	// 설정 클래스 등록만 한다
}
