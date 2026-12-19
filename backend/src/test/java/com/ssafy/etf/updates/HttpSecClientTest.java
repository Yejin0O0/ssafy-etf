package com.ssafy.etf.updates;

import static org.assertj.core.api.Assertions.*;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.*;
import static org.springframework.test.web.client.response.MockRestResponseCreators.*;

import java.time.Duration;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import com.ssafy.etf.datacollect.BatchErrorType;

/**
 * SEC EDGAR 호출 (Issue #346). 실제 SEC는 부르지 않고, User-Agent는 가짜 값이다.
 */
class HttpSecClientTest {

	@Test
	@DisplayName("submissions는 CIK를 10자리로 채워 User-Agent와 함께 data.sec.gov에서 받는다")
	void fetchesSubmissionsWithUserAgent() {
		RestClient.Builder builder = RestClient.builder();
		MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
		HttpSecClient client = new HttpSecClient(builder, HttpDartClientTest.properties("k"));
		server.expect(requestTo("https://data.sec.test/submissions/CIK0001000001.json"))
			.andExpect(header(HttpHeaders.USER_AGENT, "Fake Agent test@example.com"))
			.andRespond(withSuccess("{}", MediaType.APPLICATION_JSON));
		server.expect(requestTo(
			"https://www.sec.test/Archives/edgar/data/1000001/000100000126000010/0001000001-26-000010-index-headers.html"))
			.andRespond(withStatus(HttpStatus.TOO_MANY_REQUESTS));
		server.expect(requestTo("https://www.sec.test/Archives/edgar/data/1000001/000100000126000010/none.htm"))
			.andRespond(withStatus(HttpStatus.NOT_FOUND));

		assertThat(client.submissions("1000001")).isEqualTo("{}");
		assertThatThrownBy(() -> client.archive("1000001", "0001000001-26-000010",
			"0001000001-26-000010-index-headers.html")).isInstanceOfSatisfying(UpdateCallException.class,
				e -> assertThat(e.errorType()).isEqualTo(BatchErrorType.TRANSIENT_CALL));
		assertThatThrownBy(() -> client.archive("1000001", "0001000001-26-000010", "none.htm"))
			.isInstanceOfSatisfying(UpdateCallException.class,
				e -> assertThat(e.errorType()).isEqualTo(BatchErrorType.VALIDATION));
		server.verify();
	}

	@Test
	@DisplayName("User-Agent가 비어 있으면 부르지 않고 ③ 인증·요청 오류다")
	void blankUserAgentIsAuthError() {
		UpdateProperties properties = new UpdateProperties(HttpDartClientTest.properties("k").dart(),
			new UpdateProperties.Sec("https://data.sec.test", "https://www.sec.test", " ", Duration.ZERO),
			Duration.ZERO);
		RestClient.Builder builder = RestClient.builder();
		MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();

		assertThatThrownBy(new HttpSecClient(builder, properties)::companyTickers).isInstanceOfSatisfying(
			UpdateCallException.class, e -> assertThat(e.errorType()).isEqualTo(BatchErrorType.AUTH_REQUEST));
		server.verify();
	}
}
