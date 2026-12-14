package com.ssafy.etf.datacollect;

import static org.assertj.core.api.Assertions.*;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.*;
import static org.springframework.test.web.client.response.MockRestResponseCreators.*;

import java.time.Duration;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import com.ssafy.etf.datacollect.EtfroCallException.Kind;

/**
 * ETFro 종목 JSON을 받아 오고 실패를 재시도 표의 유형으로 나눈다 (Issue #216, data-pipeline.md 재시도). 실제 ETFro는 부르지 않는다.
 */
class HttpEtfroClientTest {

	private MockRestServiceServer server;
	private HttpEtfroClient client;

	@BeforeEach
	void setUp() {
		RestClient.Builder builder = RestClient.builder();
		server = MockRestServiceServer.bindTo(builder).build();
		client = new HttpEtfroClient(builder, new EtfroProperties("https://etfro.test", Duration.ofMillis(200)));
	}

	@Test
	@DisplayName("종목코드로 /etf/{코드}.json을 GET으로 받아 본문을 돌려준다")
	void fetchesTickerJson() {
		server.expect(requestTo("https://etfro.test/etf/900001.json"))
			.andExpect(method(HttpMethod.GET))
			.andRespond(withSuccess("{\"code\": \"900001\"}", MediaType.APPLICATION_JSON));

		assertThat(client.fetch("900001")).isEqualTo("{\"code\": \"900001\"}");
		server.verify();
	}

	@ParameterizedTest(name = "{0} → {1}")
	@CsvSource({"400, AUTH_REQUEST", "401, AUTH_REQUEST", "403, AUTH_REQUEST", "404, NOT_FOUND",
		"410, NOT_FOUND", "408, TRANSIENT", "429, RATE_LIMITED", "500, TRANSIENT", "503, TRANSIENT"})
	@DisplayName("응답 상태를 ③ 인증·요청 오류, 종목 없음, 호출 제한, ① 일시적 실패로 나눈다")
	void classifiesErrorStatus(int status, Kind kind) {
		server.expect(requestTo("https://etfro.test/etf/900001.json"))
			.andRespond(withStatus(HttpStatus.valueOf(status)));

		assertThatThrownBy(() -> client.fetch("900001")).isInstanceOfSatisfying(EtfroCallException.class,
			e -> assertThat(e.kind()).isEqualTo(kind));
	}

	@Test
	@DisplayName("연결 실패·타임아웃 같은 호출 예외는 ① 일시적 실패다")
	void treatsIoErrorAsTransient() {
		server.expect(requestTo("https://etfro.test/etf/900001.json"))
			.andRespond(withException(new java.net.SocketTimeoutException()));

		assertThatThrownBy(() -> client.fetch("900001")).isInstanceOfSatisfying(EtfroCallException.class,
			e -> assertThat(e.kind()).isEqualTo(Kind.TRANSIENT));
	}
}
