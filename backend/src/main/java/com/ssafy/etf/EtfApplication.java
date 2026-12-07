package com.ssafy.etf;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.security.autoconfigure.UserDetailsServiceAutoConfiguration;

/**
 * 로그인은 Access 토큰 필터로만 한다. Spring Security 기본 사용자(생성 비밀번호)는 만들지 않는다.
 */
@SpringBootApplication(exclude = UserDetailsServiceAutoConfiguration.class)
public class EtfApplication {

	public static void main(String[] args) {
		SpringApplication.run(EtfApplication.class, args);
	}
}
