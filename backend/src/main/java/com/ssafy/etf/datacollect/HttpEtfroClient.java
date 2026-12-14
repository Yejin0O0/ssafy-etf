package com.ssafy.etf.datacollect;

import java.net.http.HttpClient;
import java.time.Duration;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

import com.ssafy.etf.datacollect.EtfroCallException.Kind;

/**
 * ETFro 종목 JSON({@code GET /etf/{코드}.json})을 받는다. 재시도와 호출 간격은 {@link EtfroCollectionService}가 맡고, 이 클래스는 한 번만
 * 부른 결과를 재시도 표의 유형으로 나눠 돌려준다.
 */
@Component
@EnableConfigurationProperties(EtfroProperties.class)
public class HttpEtfroClient implements EtfroClient {

	private static final Duration CONNECT_TIMEOUT = Duration.ofSeconds(5);
	private static final Duration READ_TIMEOUT = Duration.ofSeconds(15);

	private final RestClient restClient;

	@Autowired
	public HttpEtfroClient(EtfroProperties properties) {
		this(RestClient.builder().requestFactory(requestFactory()), properties);
	}

	HttpEtfroClient(RestClient.Builder builder, EtfroProperties properties) {
		this.restClient = builder.baseUrl(properties.baseUrl()).build();
	}

	private static JdkClientHttpRequestFactory requestFactory() {
		JdkClientHttpRequestFactory factory = new JdkClientHttpRequestFactory(
			HttpClient.newBuilder().connectTimeout(CONNECT_TIMEOUT).build());
		factory.setReadTimeout(READ_TIMEOUT);
		return factory;
	}

	@Override
	public String fetch(String ticker) {
		try {
			return restClient.get().uri("/etf/{ticker}.json", ticker).retrieve().body(String.class);
		} catch (RestClientResponseException e) {
			// 응답 본문은 담지 않는다(data-pipeline.md 실제 데이터 노출 금지)
			HttpStatusCode status = e.getStatusCode();
			throw new EtfroCallException(kind(status), "ETFro 응답 상태 " + status.value(), e);
		} catch (RestClientException e) {
			throw new EtfroCallException(Kind.TRANSIENT, "ETFro 호출 실패: " + e.getClass().getSimpleName(), e);
		}
	}

	private static Kind kind(HttpStatusCode status) {
		if (status.value() == 429) {
			return Kind.RATE_LIMITED;
		}
		if (status.value() == 404 || status.value() == 410) {
			return Kind.NOT_FOUND;
		}
		// 408(요청 시간 초과)은 일시적 실패다. ③은 400·401·403과 그 밖의 요청 오류다
		return status.is5xxServerError() || status.value() == 408 ? Kind.TRANSIENT : Kind.AUTH_REQUEST;
	}
}
