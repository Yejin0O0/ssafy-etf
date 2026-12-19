package com.ssafy.etf.updates;

import static org.assertj.core.api.Assertions.*;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.*;
import static org.springframework.test.web.client.response.MockRestResponseCreators.*;

import java.time.Duration;
import java.time.LocalDate;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import com.ssafy.etf.datacollect.BatchErrorType;

/**
 * ECOS 호출 (Issue #350). 실제 ECOS는 부르지 않고, 키는 가짜 값이다.
 */
class HttpEcosClientTest {

	private static final String KEY = "fake-ecos-key-0123456789";

	@Test
	@DisplayName("기준금리 일별 값은 통계표 722Y001·항목 0101000·주기 D로 기간을 붙여 GET으로 받는다")
	void fetchesBaseRates() {
		RestClient.Builder builder = RestClient.builder();
		MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
		server.expect(requestTo("https://ecos.test/api/StatisticSearch/" + KEY
			+ "/json/kr/1/100000/722Y001/D/20970101/20970306/0101000"))
			.andExpect(method(HttpMethod.GET))
			.andRespond(withSuccess("{\"StatisticSearch\":{}}", MediaType.APPLICATION_JSON));

		assertThat(new HttpEcosClient(builder, properties(KEY)).baseRates(LocalDate.of(2097, 1, 1),
			LocalDate.of(2097, 3, 6))).isEqualTo("{\"StatisticSearch\":{}}");
		server.verify();
	}

	@Test
	@DisplayName("호출이 실패해도 예외 메시지와 원인에 키가 남지 않는다. 5xx는 ①, 4xx는 ③이다")
	void failureDoesNotLeakKey() {
		RestClient.Builder builder = RestClient.builder();
		MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
		server.expect(requestTo(org.hamcrest.Matchers.containsString("/StatisticSearch/")))
			.andRespond(withStatus(HttpStatus.SERVICE_UNAVAILABLE));
		server.expect(requestTo(org.hamcrest.Matchers.containsString("/StatisticSearch/")))
			.andRespond(withStatus(HttpStatus.FORBIDDEN));
		HttpEcosClient client = new HttpEcosClient(builder, properties(KEY));
		LocalDate day = LocalDate.of(2097, 3, 6);

		assertThatThrownBy(() -> client.baseRates(day, day)).isInstanceOfSatisfying(UpdateCallException.class, e -> {
			assertThat(e.errorType()).isEqualTo(BatchErrorType.TRANSIENT_CALL);
			assertThat(e.getMessage()).doesNotContain(KEY);
			assertThat(e.getCause()).isNull();
		});
		assertThatThrownBy(() -> client.baseRates(day, day)).isInstanceOfSatisfying(UpdateCallException.class, e -> {
			assertThat(e.errorType()).isEqualTo(BatchErrorType.AUTH_REQUEST);
			assertThat(e.getMessage()).doesNotContain(KEY);
		});
	}

	@Test
	@DisplayName("키가 비어 있으면 부르지 않고 ③으로 끝낸다")
	void blankKeyFailsBeforeCall() {
		RestClient.Builder builder = RestClient.builder();
		MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
		LocalDate day = LocalDate.of(2097, 3, 6);

		assertThatThrownBy(() -> new HttpEcosClient(builder, properties("")).baseRates(day, day))
			.isInstanceOfSatisfying(UpdateCallException.class,
				e -> assertThat(e.errorType()).isEqualTo(BatchErrorType.AUTH_REQUEST));
		server.verify();
	}

	private static EcosProperties properties(String key) {
		return new EcosProperties("https://ecos.test/api", key, Duration.ZERO);
	}
}
