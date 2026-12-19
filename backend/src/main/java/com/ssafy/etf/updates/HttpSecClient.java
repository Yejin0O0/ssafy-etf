package com.ssafy.etf.updates;

import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

import com.ssafy.etf.datacollect.BatchErrorType;

/**
 * SEC EDGAR를 부른다. User-Agent에 {@code SEC_USER_AGENT}(이름과 연락처)를 넣는다. 비어 있으면 SEC가 403을 주므로 부르지 않고 ③으로
 * 끝낸다. 실패 예외에는 User-Agent와 원인 예외를 담지 않는다.
 */
@Component
public class HttpSecClient implements SecClient {

	private final RestClient dataClient;
	private final RestClient wwwClient;
	private final String userAgent;

	@Autowired
	public HttpSecClient(UpdateProperties properties) {
		this(RestClient.builder().requestFactory(HttpDartClient.requestFactory()), properties);
	}

	HttpSecClient(RestClient.Builder builder, UpdateProperties properties) {
		this.dataClient = builder.clone().baseUrl(properties.sec().dataBaseUrl()).build();
		this.wwwClient = builder.clone().baseUrl(properties.sec().wwwBaseUrl()).build();
		this.userAgent = properties.sec().userAgent();
	}

	@Override
	public String companyTickers() {
		return get(wwwClient, "company_tickers", "/files/company_tickers.json");
	}

	@Override
	public String submissions(String cik) {
		return get(dataClient, "submissions", "/submissions/CIK" + "0".repeat(Math.max(0, 10 - cik.length())) + cik
			+ ".json");
	}

	@Override
	public String archive(String cik, String accessionNumber, String fileName) {
		return get(wwwClient, "archive", "/Archives/edgar/data/" + cik + "/" + accessionNumber.replace("-", "") + "/"
			+ fileName);
	}

	private String get(RestClient client, String what, String path) {
		if (userAgent == null || userAgent.isBlank()) {
			throw new UpdateCallException(BatchErrorType.AUTH_REQUEST, "SEC_USER_AGENT가 비어 있다");
		}
		try {
			byte[] body = client.get().uri(path).header(HttpHeaders.USER_AGENT, userAgent).retrieve().body(
				byte[].class);
			return decode(body == null ? new byte[0] : body);
		} catch (RestClientResponseException e) {
			int status = e.getStatusCode().value();
			throw new UpdateCallException(UpdateHttpStatus.errorType(status), "SEC " + what + " 응답 상태 " + status);
		} catch (RestClientException e) {
			throw new UpdateCallException(BatchErrorType.TRANSIENT_CALL,
				"SEC " + what + " 호출 실패: " + e.getClass().getSimpleName());
		}
	}

	/** UTF-8로 읽고, 아니면 Windows-1252로 읽는다(오래된 EDGAR 문서) */
	private static String decode(byte[] body) {
		try {
			return StandardCharsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT)
				.onUnmappableCharacter(CodingErrorAction.REPORT).decode(ByteBuffer.wrap(body)).toString();
		} catch (CharacterCodingException e) {
			return new String(body, java.nio.charset.Charset.forName("windows-1252"));
		}
	}
}
