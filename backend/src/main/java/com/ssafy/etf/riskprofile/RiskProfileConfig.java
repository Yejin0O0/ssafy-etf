package com.ssafy.etf.riskprofile;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * 문항 리소스를 시작할 때 한 번 읽어 조회와 채점이 같은 문항 버전을 쓰게 한다.
 */
@Configuration
public class RiskProfileConfig {

	@Bean
	public RiskProfileQuestions riskProfileQuestions() {
		return RiskProfileQuestions.load();
	}
}
