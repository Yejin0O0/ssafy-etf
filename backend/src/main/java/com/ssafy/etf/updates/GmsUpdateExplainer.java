package com.ssafy.etf.updates;

import java.net.http.HttpClient;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

import com.ssafy.etf.datacollect.BatchErrorType;
import com.ssafy.etf.recommendation.EtfEmbeddingProperties;
import com.ssafy.etf.recommendation.GmsEmbeddingClient;

import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * SSAFY GMS를 거쳐 OpenAI 호환 Chat Completions API로 소식 해설을 만들고 검사한다 (UPD-06, ADR 0038). 주소와 키는 ETF 임베딩과 같은
 * 설정({@code GMS_BASE_URL}, {@code GMS_API_KEY})을 쓴다. temperature 0, strict JSON 스키마로 부른다. 공개 공시의 원문 발췌만 보내고
 * 회원 정보와 KRX·ETFro 값은 보내지 않는다. 예외 메시지에는 상태 코드와 오류 종류만 넣는다(키·원문·해설·프롬프트 없음).
 */
@Component
public class GmsUpdateExplainer implements UpdateExplainer {

	private static final Duration CONNECT_TIMEOUT = Duration.ofSeconds(5);
	/** 표본에서 호출당 5~11초였다(updates-sources.md 6절). 배치라 넉넉히 둔다 */
	private static final Duration READ_TIMEOUT = Duration.ofSeconds(60);
	private static final JsonMapper JSON = JsonMapper.builder().build();

	private final boolean enabled;
	private final String model;
	private final String apiKey;
	private final String completionsUri;
	private final String addressProblem;
	private final RestClient restClient;

	@Autowired
	public GmsUpdateExplainer(EtfEmbeddingProperties gms, UpdateExplainProperties properties) {
		this(gms, properties, READ_TIMEOUT);
	}

	GmsUpdateExplainer(EtfEmbeddingProperties gms, UpdateExplainProperties properties, Duration readTimeout) {
		this.enabled = properties.enabled();
		this.model = properties.model();
		this.apiKey = gms.apiKey();
		this.completionsUri = isBlank(gms.baseUrl()) ? null
			: gms.baseUrl().strip().replaceAll("/+$", "") + "/chat/completions";
		this.addressProblem = completionsUri == null ? "GMS_BASE_URL 미설정"
			: GmsEmbeddingClient.checkAddress(completionsUri);
		JdkClientHttpRequestFactory factory = new JdkClientHttpRequestFactory(
			HttpClient.newBuilder().connectTimeout(CONNECT_TIMEOUT).build());
		factory.setReadTimeout(readTimeout);
		this.restClient = RestClient.builder().requestFactory(factory).build();
	}

	@Override
	public String explain(String llmInput, UpdateExplanationRules rules) {
		return complete(rules.explainPrompt(), llmInput, "update_explanation", explanationSchema());
	}

	@Override
	public ReviewVerdict review(UpdateExplanation explanation, UpdateExplanationRules rules) {
		String content = complete(rules.reviewPrompt(), JSON.writeValueAsString(explanation), "update_review",
			reviewSchema());
		try {
			JsonNode node = JSON.readTree(content);
			JsonNode forbidden = node.get("forbiddenExpression");
			JsonNode mismatch = node.get("numberMismatch");
			if (forbidden == null || !forbidden.isBoolean() || mismatch == null || !mismatch.isBoolean()) {
				return ReviewVerdict.UNREADABLE;
			}
			return new ReviewVerdict(forbidden.booleanValue(), mismatch.booleanValue());
		} catch (JacksonException e) {
			return ReviewVerdict.UNREADABLE;
		}
	}

	/** 응답 내용 글. 내용이 없으면 빈 글이다(검사에서 스키마 실패가 된다) */
	private String complete(String systemPrompt, String userContent, String schemaName, Map<String, Object> schema) {
		if (!enabled) {
			throw new UpdateExplainerUnavailableException(BatchErrorType.AUTH_REQUEST, "해설 LLM이 꺼져 있다");
		}
		if (addressProblem != null) {
			throw new UpdateExplainerUnavailableException(BatchErrorType.AUTH_REQUEST, addressProblem);
		}
		if (isBlank(apiKey)) {
			throw new UpdateExplainerUnavailableException(BatchErrorType.AUTH_REQUEST, "GMS_API_KEY 미설정");
		}
		Map<String, Object> body = new LinkedHashMap<>();
		body.put("model", model);
		body.put("temperature", 0);
		body.put("messages", List.of(Map.of("role", "system", "content", systemPrompt),
			Map.of("role", "user", "content", userContent)));
		body.put("response_format", Map.of("type", "json_schema", "json_schema",
			Map.of("name", schemaName, "strict", true, "schema", schema)));
		Result result;
		try {
			result = restClient.post()
				.uri(completionsUri)
				.header(HttpHeaders.AUTHORIZATION, "Bearer " + apiKey)
				.contentType(MediaType.APPLICATION_JSON)
				.body(body)
				.retrieve()
				.body(Result.class);
		} catch (RestClientResponseException ex) {
			// 응답 본문, 요청 헤더(API 키), 요청 주소, 원문은 남기지 않는다
			int status = ex.getStatusCode().value();
			if (status == 400) {
				// 키·한도 문제가 아니라 이 요청의 문제다. 시도로 세어 한 소식이 실행 전체를 막지 않게 한다
				throw new UpdateExplainerRejectedException("GMS 요청 거절 status=400", ex);
			}
			throw new UpdateExplainerUnavailableException(errorType(status), "GMS 오류 응답 status=" + status, ex);
		} catch (RestClientException ex) {
			throw new UpdateExplainerUnavailableException(BatchErrorType.TRANSIENT_CALL,
				"GMS 호출 실패 cause=" + ex.getClass().getSimpleName(), ex);
		}
		Choice choice = result == null || result.choices() == null || result.choices().isEmpty() ? null
			: result.choices().getFirst();
		String content = choice == null || choice.message() == null ? null : choice.message().content();
		return content == null ? "" : content;
	}

	/** 401·403은 ③ 인증·요청 오류, 그 밖(429 한도, 5xx)은 ① 일시적 호출 실패 */
	private static BatchErrorType errorType(int status) {
		return status == 401 || status == 403 ? BatchErrorType.AUTH_REQUEST
			: BatchErrorType.TRANSIENT_CALL;
	}

	/** updates-content.md 5절 */
	private static Map<String, Object> explanationSchema() {
		Map<String, Object> item = object(Map.of("sentence", string(), "evidence", string()));
		Map<String, Object> term = object(Map.of("term", string(), "description", string()));
		Map<String, Object> properties = new LinkedHashMap<>();
		properties.put("summary", string());
		properties.put("items", Map.of("type", "array", "items", item));
		properties.put("terms", Map.of("type", "array", "items", term));
		return object(properties);
	}

	private static Map<String, Object> reviewSchema() {
		Map<String, Object> properties = new LinkedHashMap<>();
		properties.put("forbiddenExpression", Map.of("type", "boolean"));
		properties.put("numberMismatch", Map.of("type", "boolean"));
		return object(properties);
	}

	private static Map<String, Object> object(Map<String, Object> properties) {
		return Map.of("type", "object", "properties", properties, "required", List.copyOf(properties.keySet()),
			"additionalProperties", false);
	}

	private static Map<String, Object> string() {
		return Map.of("type", "string");
	}

	private static boolean isBlank(String value) {
		return value == null || value.isBlank();
	}

	/** Chat Completions 응답에서 쓰는 부분 */
	private record Result(List<Choice> choices) {
	}

	private record Choice(Message message) {
	}

	private record Message(String content) {
	}
}
