package com.ssafy.etf.updates;

import static org.assertj.core.api.Assertions.*;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.*;
import static org.springframework.test.web.client.response.MockRestResponseCreators.*;

import java.time.Duration;
import java.time.LocalDate;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import com.ssafy.etf.datacollect.BatchErrorType;

/**
 * Open DART 호출 (Issue #346). 실제 DART는 부르지 않고, 키는 가짜 값이다.
 */
class HttpDartClientTest {

	private static final String KEY = "fake-dart-key-0123456789";

	private MockRestServiceServer server;
	private HttpDartClient client;

	@BeforeEach
	void setUp() {
		RestClient.Builder builder = RestClient.builder();
		server = MockRestServiceServer.bindTo(builder).build();
		client = new HttpDartClient(builder, properties(KEY));
	}

	@Test
	@DisplayName("공시 목록은 기간·공시 유형·쪽 번호와 키를 붙여 GET으로 받는다")
	void fetchesList() {
		server.expect(requestTo("https://dart.test/api/list.json?bgn_de=20261211&end_de=20261218&pblntf_ty=B"
			+ "&page_no=2&page_count=100&corp_code=00000001&crtfc_key=" + KEY))
			.andExpect(method(HttpMethod.GET))
			.andRespond(withSuccess("{\"status\":\"013\"}", MediaType.APPLICATION_JSON));

		assertThat(client.list(new DartListQuery(LocalDate.of(2026, 12, 11), LocalDate.of(2026, 12, 18), "B",
			"00000001", 2))).isEqualTo("{\"status\":\"013\"}");
		server.verify();
	}

	@Test
	@DisplayName("호출이 실패해도 예외 메시지와 원인에 키가 남지 않는다. 5xx는 ①, 4xx는 ③이다")
	void failureDoesNotLeakKey() {
		server.expect(requestTo(org.hamcrest.Matchers.containsString("/document.xml")))
			.andRespond(withStatus(HttpStatus.SERVICE_UNAVAILABLE));
		server.expect(requestTo(org.hamcrest.Matchers.containsString("/document.xml")))
			.andRespond(withStatus(HttpStatus.FORBIDDEN));

		assertThatThrownBy(() -> client.document("20261218000001")).isInstanceOfSatisfying(
			UpdateCallException.class, e -> {
				assertThat(e.errorType()).isEqualTo(BatchErrorType.TRANSIENT_CALL);
				assertThat(e.getMessage()).doesNotContain(KEY);
				assertThat(e.getCause()).isNull();
			});
		assertThatThrownBy(() -> client.document("20261218000001")).isInstanceOfSatisfying(
			UpdateCallException.class, e -> {
				assertThat(e.errorType()).isEqualTo(BatchErrorType.AUTH_REQUEST);
				assertThat(e.getMessage()).doesNotContain(KEY);
				assertThat(e.getCause()).isNull();
			});
	}

	@Test
	@DisplayName("키가 비어 있으면 부르지 않고 ③ 인증·요청 오류다")
	void blankKeyIsAuthError() {
		RestClient.Builder builder = RestClient.builder();
		MockRestServiceServer noCall = MockRestServiceServer.bindTo(builder).build();
		HttpDartClient blank = new HttpDartClient(builder, properties(""));

		assertThatThrownBy(blank::corpCodes).isInstanceOfSatisfying(UpdateCallException.class,
			e -> assertThat(e.errorType()).isEqualTo(BatchErrorType.AUTH_REQUEST));
		noCall.verify();
	}

	static UpdateProperties properties(String key) {
		return new UpdateProperties(new UpdateProperties.Dart("https://dart.test/api", key, Duration.ZERO),
			new UpdateProperties.Sec("https://data.sec.test", "https://www.sec.test", "Fake Agent test@example.com",
				Duration.ZERO),
			Duration.ZERO);
	}
}
