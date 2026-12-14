package com.ssafy.etf.datacollect;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Configuration;

/**
 * KRX Open API 설정을 읽는다.
 */
@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(KrxProperties.class)
public class KrxConfig {
	// 설정 클래스 등록만 한다
}
