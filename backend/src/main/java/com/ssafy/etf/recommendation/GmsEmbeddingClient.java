package com.ssafy.etf.recommendation;

import java.net.URI;
import java.net.URISyntaxException;
import java.net.http.HttpClient;
import java.time.Duration;
import java.util.List;
import java.util.Set;

import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

/**
 * SSAFY GMS를 거쳐 OpenAI 임베딩 API를 부른다 (ADR 0024). 별도 AI 라이브러리 없이 {@link RestClient}로 한 API만 부른다. 요청은 배치에서만
 * 하고, 사용자 요청 중에는 부르지 않는다.
 */
@Component
public class GmsEmbeddingClient implements EmbeddingClient {
	private static final Duration CONNECT_TIMEOUT = Duration.ofSeconds(5);
	private static final Duration READ_TIMEOUT = Duration.ofSeconds(30);
	/** HTTP를 허용하는 같은 PC 주소. 테스트의 가짜 서버용이다. 그 밖의 주소에는 HTTPS로만 키를 보낸다 */
	private static final Set<String> LOOPBACK_HOSTS = Set.of("localhost", "127.0.0.1", "[::1]");

	private final String model;
	private final int dimensions;
	private final String apiKey;
	private final String embeddingsUri;
	private final String addressProblem;
	private final RestClient restClient;

	public GmsEmbeddingClient(EtfEmbeddingProperties properties) {
		this.model = properties.model();
		this.dimensions = properties.dimensions();
		this.apiKey = properties.apiKey();
		this.embeddingsUri = isBlank(properties.baseUrl()) ? null
			: properties.baseUrl().strip().replaceAll("/+$", "") + "/embeddings";
		this.addressProblem = embeddingsUri == null ? "GMS_BASE_URL 미설정" : checkAddress(embeddingsUri);
		JdkClientHttpRequestFactory factory = new JdkClientHttpRequestFactory(
			HttpClient.newBuilder().connectTimeout(CONNECT_TIMEOUT).build());
		factory.setReadTimeout(READ_TIMEOUT);
		this.restClient = RestClient.builder().requestFactory(factory).build();
	}

	@Override
	public float[] embed(String text) {
		if (addressProblem != null) {
			throw new EmbeddingAuthException(addressProblem);
		}
		if (isBlank(apiKey)) {
			throw new EmbeddingAuthException("GMS_API_KEY 미설정");
		}
		Result result;
		try {
			result = restClient.post().uri(embeddingsUri)
				.header(HttpHeaders.AUTHORIZATION, "Bearer " + apiKey)
				.contentType(MediaType.APPLICATION_JSON)
				.body(new Body(model, text))
				.retrieve()
				.body(Result.class);
		} catch (RestClientResponseException ex) {
			// 응답 본문, 요청 헤더(API 키), 요청 주소는 남기지 않는다
			String message = "임베딩 API 오류 응답 status=" + ex.getStatusCode().value();
			int status = ex.getStatusCode().value();
			if (status == 401 || status == 403) {
				throw new EmbeddingAuthException(message, ex);
			}
			throw new EmbeddingFailedException(message, ex);
		} catch (RestClientException ex) {
			throw new EmbeddingFailedException("임베딩 API 호출 실패 cause=" + ex.getClass().getSimpleName(), ex);
		}
		Item first = result == null || result.data() == null || result.data().isEmpty() ? null
			: result.data().getFirst();
		if (first == null || first.embedding() == null || first.embedding().length == 0) {
			throw new EmbeddingFailedException("임베딩 API 응답에 벡터가 없다");
		}
		if (first.embedding().length != dimensions) {
			throw new EmbeddingFailedException(
				"임베딩 차원이 다르다 expected=" + dimensions + ", actual=" + first.embedding().length);
		}
		if (!isUsable(first.embedding())) {
			throw new EmbeddingFailedException("코사인 유사도에 쓸 수 없는 벡터다(모든 성분이 0이거나 유한하지 않은 값)");
		}
		return first.embedding();
	}

	@Override
	public String model() {
		return model;
	}

	/**
	 * API 키를 실어 보내도 되는 주소인지 본다. 문제가 없으면 null. 메시지에 주소를 넣지 않는다. 자연어 검색의 GMS LLM 호출도 쓴다(ADR 0036).
	 */
	public static String checkAddress(String uri) {
		URI parsed;
		try {
			parsed = new URI(uri);
		} catch (URISyntaxException ex) {
			return "GMS_BASE_URL 형식 오류";
		}
		String scheme = parsed.getScheme() == null ? "" : parsed.getScheme().toLowerCase();
		String host = parsed.getHost() == null ? "" : parsed.getHost().toLowerCase();
		if (host.isEmpty()) {
			return "GMS_BASE_URL 형식 오류";
		}
		if (scheme.equals("https") || (scheme.equals("http") && LOOPBACK_HOSTS.contains(host))) {
			return null;
		}
		return "GMS_BASE_URL은 HTTPS 주소여야 한다";
	}

	/** 모든 성분이 유한하고, 0이 아닌 성분이 하나 이상 있어야 코사인 유사도를 계산할 수 있다 */
	private static boolean isUsable(float[] vector) {
		boolean nonZero = false;
		for (float value : vector) {
			if (!Float.isFinite(value)) {
				return false;
			}
			nonZero |= value != 0f;
		}
		return nonZero;
	}

	private static boolean isBlank(String value) {
		return value == null || value.isBlank();
	}

	/** OpenAI 임베딩 요청 본문 */
	private record Body(String model, String input) {
	}

	/** OpenAI 임베딩 응답에서 쓰는 부분 */
	private record Result(List<Item> data) {
	}

	private record Item(float[] embedding) {
	}
}
