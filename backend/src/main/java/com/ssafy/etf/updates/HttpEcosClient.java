package com.ssafy.etf.updates;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

import com.ssafy.etf.datacollect.BatchErrorType;

/**
 * ECOS 통계 조회({@code StatisticSearch})를 부른다. 키가 요청 주소의 경로에 들어가므로, 실패 예외에는 원인 예외와 주소를 담지 않는다
 * (HTTP 클라이언트 예외 메시지에 요청 주소가 들어 있다). 키가 비어 있으면 부르지 않고 ③으로 끝낸다.
 */
@Component
public class HttpEcosClient implements EcosClient {

	/** 한 번에 받을 수 있는 최대 행 수(updates-sources.md 5절) */
	static final int MAX_ROWS = 100_000;
	static final String STAT_CODE = "722Y001";
	static final String ITEM_CODE = "0101000";

	private final RestClient restClient;
	private final String apiKey;

	@Autowired
	public HttpEcosClient(EcosProperties properties) {
		this(RestClient.builder().requestFactory(HttpDartClient.requestFactory()), properties);
	}

	HttpEcosClient(RestClient.Builder builder, EcosProperties properties) {
		this.restClient = builder.baseUrl(properties.baseUrl()).build();
		this.apiKey = properties.apiKey();
	}

	@Override
	public String baseRates(LocalDate from, LocalDate to) {
		if (apiKey == null || apiKey.isBlank()) {
			throw new UpdateCallException(BatchErrorType.AUTH_REQUEST, "ECOS_API_KEY가 비어 있다");
		}
		DateTimeFormatter format = DateTimeFormatter.BASIC_ISO_DATE;
		try {
			return restClient.get()
				.uri("/StatisticSearch/{key}/json/kr/1/{rows}/{stat}/D/{from}/{to}/{item}", apiKey, MAX_ROWS,
					STAT_CODE, from.format(format), to.format(format), ITEM_CODE)
				.retrieve().body(String.class);
		} catch (RestClientResponseException e) {
			int status = e.getStatusCode().value();
			throw new UpdateCallException(UpdateHttpStatus.errorType(status), "ECOS 응답 상태 " + status);
		} catch (RestClientException e) {
			throw new UpdateCallException(BatchErrorType.TRANSIENT_CALL, "ECOS 호출 실패: " + e.getClass().getSimpleName());
		}
	}
}
