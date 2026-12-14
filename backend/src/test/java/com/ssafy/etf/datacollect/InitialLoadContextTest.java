package com.ssafy.etf.datacollect;

import static org.assertj.core.api.Assertions.*;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.context.ApplicationContext;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;

import com.ssafy.etf.support.TestDatabaseCondition;
import com.ssafy.etf.support.TestDatabaseConfig;

/**
 * 초기 적재 명령은 웹 서버 없이 켜진다 (Issue #225). 그 상태에서도 앱 전체 컨텍스트가 떠야 적재가 시작된다. 적재 자체는 돌리지 않는다(옵션을 주지 않는다).
 */
@SpringBootTest(webEnvironment = WebEnvironment.NONE, properties = "auth.jwt.secret=test-only-jwt-secret-0123456789abcdef")
@ActiveProfiles("local")
@Import(TestDatabaseConfig.class)
@ExtendWith(TestDatabaseCondition.class)
class InitialLoadContextTest {

	@Autowired
	private ApplicationContext context;

	@Test
	@DisplayName("웹 서버 없이 켜도 컨텍스트가 뜨고 적재에 필요한 빈이 있다")
	void contextStartsWithoutWebServer() {
		assertThat(context.getBean(InitialLoadService.class)).isNotNull();
		assertThat(context.getBean(BatchRunner.class)).isNotNull();
	}
}
