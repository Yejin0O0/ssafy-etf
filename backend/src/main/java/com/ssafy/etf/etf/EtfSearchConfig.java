package com.ssafy.etf.etf;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Configuration;

/** 자연어 검색 설정을 읽는다 (ADR 0036). */
@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(EtfSearchProperties.class)
public class EtfSearchConfig {
	// 설정 클래스 등록만 한다
}
