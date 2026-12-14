package com.ssafy.etf.datacollect;

import static org.assertj.core.api.Assertions.*;
import static org.springframework.test.web.client.ExpectedCount.*;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.*;
import static org.springframework.test.web.client.response.MockRestResponseCreators.*;

import java.net.SocketTimeoutException;
import java.time.Duration;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

/**
 * KRX Open API 일별 시세 호출과 재시도 (data-pipeline.md 재시도 ①·③, Issue #215). 실제 KRX를 부르지 않는다. 키·응답은 가짜 값이다.
 */
class KrxDailyPriceClientTest {

	private static final LocalDate BASE_DATE = LocalDate.of(2026, 12, 11);
	private static final String URL = "https://krx.test/svc/apis/etp/etf_bydd_trd?basDd=20261211";

	private MockRestServiceServer server;
	private KrxDailyPriceClient client;

	@BeforeEach
	void setUp() {
		client = clientWithKey("fake-key");
	}

	private KrxDailyPriceClient clientWithKey(String key) {
		RestClient.Builder builder = RestClient.builder();
		server = MockRestServiceServer.bindTo(builder).build();
		return new KrxDailyPriceClient(new KrxProperties("https://krx.test", key, Duration.ZERO), builder);
	}

	@Test
	@DisplayName("기준일을 basDd로, 인증키를 AUTH_KEY 헤더로 보내고 OutBlock_1 행을 문자열 맵으로 돌려준다")
	void sendsBaseDateAndAuthKeyAndReturnsRows() {
		server.expect(once(), requestTo(URL)).andExpect(method(HttpMethod.GET))
			.andExpect(header("AUTH_KEY", "fake-key"))
			.andRespond(withSuccess("""
				{"OutBlock_1": [{"BAS_DD": "20261211", "ISU_CD": "900001", "TDD_CLSPRC": "10000", "NAV": null}]}
				""", MediaType.APPLICATION_JSON));

		List<Map<String, String>> rows = client.fetch(BASE_DATE);

		assertThat(rows).singleElement().satisfies(row -> {
			assertThat(row).containsEntry("ISU_CD", "900001").containsEntry("TDD_CLSPRC", "10000");
			assertThat(row.get("NAV")).isNull();
		});
		server.verify();
	}

	@Test
	@DisplayName("데이터가 없는 날의 빈 OutBlock_1은 빈 목록이다")
	void returnsEmptyListWhenNoRows() {
		server.expect(once(), requestTo(URL))
			.andRespond(withSuccess("{\"OutBlock_1\": []}", MediaType.APPLICATION_JSON));

		assertThat(client.fetch(BASE_DATE)).isEmpty();
	}

	@ParameterizedTest
	@ValueSource(ints = {500, 503, 429, 408})
	@DisplayName("5xx·429·408은 ① 일시적 호출 실패로 3회 재시도하고, 계속 실패하면 TRANSIENT_CALL이다")
	void retriesTransientStatusThreeTimes(int status) {
		server.expect(times(4), requestTo(URL)).andRespond(withStatus(HttpStatus.valueOf(status)));

		assertThatThrownBy(() -> client.fetch(BASE_DATE)).isInstanceOfSatisfying(KrxCallException.class,
			e -> assertThat(e.errorType()).isEqualTo(BatchErrorType.TRANSIENT_CALL));
		server.verify();
	}

	@Test
	@DisplayName("타임아웃 같은 네트워크 오류도 3회 재시도하고, 재시도 중 성공하면 그 응답을 쓴다")
	void retriesNetworkErrorThenSucceeds() {
		server.expect(times(2), requestTo(URL)).andRespond(withException(new SocketTimeoutException()));
		server.expect(once(), requestTo(URL))
			.andRespond(withSuccess("{\"OutBlock_1\": [{\"ISU_CD\": \"900001\"}]}", MediaType.APPLICATION_JSON));

		assertThat(client.fetch(BASE_DATE)).hasSize(1);
		server.verify();
	}

	@Test
	@DisplayName("OutBlock_1에 null 행이 있으면 읽을 수 없는 응답으로 보고 ①로 3회 재시도한다")
	void retriesWhenRowIsNull() {
		server.expect(times(4), requestTo(URL)).andRespond(
			withSuccess("{\"OutBlock_1\": [{\"ISU_CD\": \"900001\"}, null]}", MediaType.APPLICATION_JSON));

		assertThatThrownBy(() -> client.fetch(BASE_DATE)).isInstanceOfSatisfying(KrxCallException.class,
			e -> assertThat(e.errorType()).isEqualTo(BatchErrorType.TRANSIENT_CALL));
		server.verify();
	}

	@ParameterizedTest
	@ValueSource(ints = {401, 403, 400})
	@DisplayName("401·403·400은 ③ 인증·요청 오류로 재시도하지 않는다")
	void doesNotRetryAuthOrRequestError(int status) {
		server.expect(once(), requestTo(URL)).andRespond(withStatus(HttpStatus.valueOf(status)));

		assertThatThrownBy(() -> client.fetch(BASE_DATE)).isInstanceOfSatisfying(KrxCallException.class,
			e -> assertThat(e.errorType()).isEqualTo(BatchErrorType.AUTH_REQUEST));
		server.verify();
	}

	@Test
	@DisplayName("인증키가 비어 있으면 호출하지 않고 ③ 인증·요청 오류다")
	void failsWithoutCallingWhenKeyBlank() {
		KrxDailyPriceClient noKey = clientWithKey(" ");

		assertThatThrownBy(() -> noKey.fetch(BASE_DATE)).isInstanceOfSatisfying(KrxCallException.class,
			e -> assertThat(e.errorType()).isEqualTo(BatchErrorType.AUTH_REQUEST));
		server.verify();
	}

	@Test
	@DisplayName("오류 메시지에 인증키를 넣지 않는다")
	void errorMessageHasNoKey() {
		server.expect(once(), requestTo(URL)).andRespond(withStatus(HttpStatus.UNAUTHORIZED));

		assertThatThrownBy(() -> client.fetch(BASE_DATE)).hasMessageNotContaining("fake-key");
	}
}
