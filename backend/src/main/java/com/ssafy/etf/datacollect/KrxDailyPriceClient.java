package com.ssafy.etf.datacollect;

import java.net.http.HttpClient;
import java.time.Duration;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

import com.fasterxml.jackson.annotation.JsonProperty;

import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;

/**
 * KRX Open API ETF 일별매매정보({@code etf_bydd_trd})를 기준일 단위로 부른다 (field-mapping.md KRX 절). 기준일 1회 호출로 전 종목을 받는다.
 * <ul>
 *   <li>① 네트워크 오류·타임아웃·5xx·408·429와 읽을 수 없는 응답은 같은 호출 안에서 간격을 두 배씩 늘려 3회 재시도한다.</li>
 *   <li>③ 401·403·400과 그 밖의 4xx는 재시도하지 않는다. 인증키가 비어 있으면 부르지 않는다.</li>
 * </ul>
 * 인증키·응답 본문은 로그와 예외 메시지에 남기지 않는다.
 */
@Component
public class KrxDailyPriceClient {

	private static final Logger log = LoggerFactory.getLogger(KrxDailyPriceClient.class);

	static final int MAX_RETRIES = 3;
	static final String AUTH_KEY_MISSING = "KRX_AUTH_KEY 미설정";
	static final String UNREADABLE_RESPONSE = "KRX 응답을 읽을 수 없다";
	static final String NULL_RESPONSE_ROW = "KRX 응답에 빈 행이 있다";
	static final String RETRY_INTERRUPTED = "KRX 재시도 대기 중 중단";
	private static final String PATH = "/svc/apis/etp/etf_bydd_trd";
	private static final Duration CONNECT_TIMEOUT = Duration.ofSeconds(5);
	private static final Duration READ_TIMEOUT = Duration.ofSeconds(30);
	private static final JsonMapper JSON = JsonMapper.builder().build();

	private final KrxProperties properties;
	private final RestClient restClient;

	@Autowired
	public KrxDailyPriceClient(KrxProperties properties) {
		this(properties, defaultBuilder());
	}

	/** 테스트가 가짜 서버를 묶은 빌더를 넣는다 */
	KrxDailyPriceClient(KrxProperties properties, RestClient.Builder builder) {
		this.properties = properties;
		this.restClient = builder.baseUrl(properties.baseUrl().strip().replaceAll("/+$", "")).build();
	}

	/**
	 * @return 응답의 {@code OutBlock_1} 행. 값은 원본 문자열이고 {@code null}은 그대로 {@code null}이다. 데이터가 없는 날은 빈 목록이다
	 * @throws KrxCallException ① 재시도 후에도 실패했거나 ③ 인증·요청 오류일 때
	 */
	public List<Map<String, String>> fetch(LocalDate baseDate) {
		if (properties.authKey() == null || properties.authKey().isBlank()) {
			throw new KrxCallException(BatchErrorType.AUTH_REQUEST, AUTH_KEY_MISSING, null);
		}
		String basDd = baseDate.format(DateTimeFormatter.BASIC_ISO_DATE);
		Duration backoff = properties.retryBackoff();
		for (int attempt = 0;; attempt++) {
			try {
				return call(basDd);
			} catch (KrxCallException e) {
				if (e.errorType() != BatchErrorType.TRANSIENT_CALL || attempt >= MAX_RETRIES) {
					throw e;
				}
				log.warn("KRX 호출 실패, 다시 시도한다: baseDate={}, retry={}, reason={}", baseDate, attempt + 1,
					e.getMessage());
				pause(backoff);
				backoff = backoff.multipliedBy(2);
			}
		}
	}

	private List<Map<String, String>> call(String basDd) {
		String body;
		try {
			body = restClient.get().uri(uri -> uri.path(PATH).queryParam("basDd", basDd).build())
				.header("AUTH_KEY", properties.authKey())
				.retrieve()
				.body(String.class);
		} catch (RestClientResponseException e) {
			int status = e.getStatusCode().value();
			BatchErrorType type = status == 408 || status == 429 || e.getStatusCode().is5xxServerError()
				? BatchErrorType.TRANSIENT_CALL : BatchErrorType.AUTH_REQUEST;
			throw new KrxCallException(type, "KRX 오류 응답 status=" + status, e);
		} catch (RestClientException e) {
			throw new KrxCallException(BatchErrorType.TRANSIENT_CALL,
				"KRX 호출 실패 cause=" + rootCauseName(e), e);
		}
		Response response;
		try {
			response = body == null ? null : JSON.readValue(body, Response.class);
		} catch (JacksonException e) {
			throw new KrxCallException(BatchErrorType.TRANSIENT_CALL, UNREADABLE_RESPONSE, e);
		}
		return toRows(response);
	}

	private static List<Map<String, String>> toRows(Response response) {
		List<Map<String, String>> rows = new ArrayList<>();
		if (response == null || response.rows() == null) {
			return rows;
		}
		for (Map<String, Object> raw : response.rows()) {
			if (raw == null) {
				// 행을 빼고 저장하면 건수·제외 비율 검증이 틀어진다. 읽을 수 없는 응답으로 보고 ①로 다시 받는다
				throw new KrxCallException(BatchErrorType.TRANSIENT_CALL, NULL_RESPONSE_ROW, null);
			}
			Map<String, String> row = new HashMap<>();
			raw.forEach((key, value) -> row.put(key, value == null ? null : value.toString()));
			rows.add(row);
		}
		return rows;
	}

	private static String rootCauseName(Throwable error) {
		Throwable cause = error;
		while (cause.getCause() != null) {
			cause = cause.getCause();
		}
		return cause.getClass().getSimpleName();
	}

	private static void pause(Duration duration) {
		if (duration.isZero() || duration.isNegative()) {
			return;
		}
		try {
			Thread.sleep(duration);
		} catch (InterruptedException e) {
			Thread.currentThread().interrupt();
			throw new KrxCallException(BatchErrorType.TRANSIENT_CALL, RETRY_INTERRUPTED, e);
		}
	}

	private static RestClient.Builder defaultBuilder() {
		JdkClientHttpRequestFactory factory = new JdkClientHttpRequestFactory(
			HttpClient.newBuilder().connectTimeout(CONNECT_TIMEOUT).build());
		factory.setReadTimeout(READ_TIMEOUT);
		return RestClient.builder().requestFactory(factory);
	}

	/** KRX 응답에서 쓰는 부분 */
	private record Response(@JsonProperty("OutBlock_1") List<Map<String, Object>> rows) {
	}
}
