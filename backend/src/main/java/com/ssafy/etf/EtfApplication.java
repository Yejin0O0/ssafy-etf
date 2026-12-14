package com.ssafy.etf;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.security.autoconfigure.UserDetailsServiceAutoConfiguration;
import org.springframework.context.ConfigurableApplicationContext;

import com.ssafy.etf.datacollect.InitialLoadCommand;

/**
 * 로그인은 Access 토큰 필터로만 한다. Spring Security 기본 사용자(생성 비밀번호)는 만들지 않는다.
 * <p>
 * {@code --batch.initial-load=true}로 켜면 배포 전 초기 적재 명령이다. 웹 서버 없이 적재만 하고 결과를 종료 코드로 남기고 끝난다
 * (data-pipeline.md 초기 적재).
 */
@SpringBootApplication(exclude = UserDetailsServiceAutoConfiguration.class)
public class EtfApplication {

	public static void main(String[] args) {
		SpringApplication application = new SpringApplication(EtfApplication.class);
		boolean initialLoad = InitialLoadCommand.isRequested(args);
		if (initialLoad) {
			application.setWebApplicationType(WebApplicationType.NONE);
		}
		ConfigurableApplicationContext context = application.run(args);
		if (initialLoad) {
			System.exit(SpringApplication.exit(context));
		}
	}
}
