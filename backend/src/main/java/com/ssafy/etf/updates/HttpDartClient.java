package com.ssafy.etf.updates;

import java.net.http.HttpClient;
import java.time.Duration;
import java.time.format.DateTimeFormatter;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;
import org.springframework.web.util.UriBuilder;

import com.ssafy.etf.datacollect.BatchErrorType;

/**
 * Open DART를 부른다. 키({@code crtfc_key})는 요청 주소에 들어가므로, 실패 예외에는 원인 예외와 주소를 담지 않는다
 * (HTTP 클라이언트 예외 메시지에 요청 주소가 들어 있다). 키가 비어 있으면 부르지 않고 ③으로 끝낸다.
 */
@Component
public class HttpDartClient implements DartClient {

	private static final Duration CONNECT_TIMEOUT = Duration.ofSeconds(5);
	private static final Duration READ_TIMEOUT = Duration.ofSeconds(60);
	private static final int PAGE_SIZE = 100;

	private final RestClient restClient;
	private final String apiKey;

	@Autowired
	public HttpDartClient(UpdateProperties properties) {
		this(RestClient.builder().requestFactory(requestFactory()), properties);
	}

	HttpDartClient(RestClient.Builder builder, UpdateProperties properties) {
		this.restClient = builder.baseUrl(properties.dart().baseUrl()).build();
		this.apiKey = properties.dart().apiKey();
	}

	static JdkClientHttpRequestFactory requestFactory() {
		JdkClientHttpRequestFactory factory = new JdkClientHttpRequestFactory(
			HttpClient.newBuilder().connectTimeout(CONNECT_TIMEOUT).followRedirects(HttpClient.Redirect.NORMAL)
				.build());
		factory.setReadTimeout(READ_TIMEOUT);
		return factory;
	}

	@Override
	public byte[] corpCodes() {
		return get("corpCode", builder -> builder.path("/corpCode.xml"), byte[].class);
	}

	@Override
	public String list(DartListQuery query) {
		DateTimeFormatter format = DateTimeFormatter.BASIC_ISO_DATE;
		return get("list", builder -> {
			builder.path("/list.json")
				.queryParam("bgn_de", query.from().format(format))
				.queryParam("end_de", query.to().format(format))
				.queryParam("pblntf_ty", query.disclosureType())
				.queryParam("page_no", query.page())
				.queryParam("page_count", PAGE_SIZE);
			if (query.corpCode() != null) {
				builder.queryParam("corp_code", query.corpCode());
			}
			return builder;
		}, String.class);
	}

	@Override
	public byte[] document(String receiptNo) {
		return get("document", builder -> builder.path("/document.xml").queryParam("rcept_no", receiptNo),
			byte[].class);
	}

	private <T> T get(String what, java.util.function.UnaryOperator<UriBuilder> uri, Class<T> type) {
		if (apiKey == null || apiKey.isBlank()) {
			throw new UpdateCallException(BatchErrorType.AUTH_REQUEST, "DART_API_KEY가 비어 있다");
		}
		try {
			return restClient.get()
				.uri(builder -> uri.apply(builder).queryParam("crtfc_key", apiKey).build())
				.retrieve().body(type);
		} catch (RestClientResponseException e) {
			int status = e.getStatusCode().value();
			throw new UpdateCallException(UpdateHttpStatus.errorType(status), "DART " + what + " 응답 상태 " + status);
		} catch (RestClientException e) {
			throw new UpdateCallException(BatchErrorType.TRANSIENT_CALL,
				"DART " + what + " 호출 실패: " + e.getClass().getSimpleName());
		}
	}
}
