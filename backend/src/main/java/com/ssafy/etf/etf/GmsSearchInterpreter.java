package com.ssafy.etf.etf;

import java.net.http.HttpClient;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

import com.ssafy.etf.recommendation.EtfEmbeddingProperties;
import com.ssafy.etf.recommendation.GmsEmbeddingClient;

import tools.jackson.core.JacksonException;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

/**
 * SSAFY GMS를 거쳐 OpenAI 호환 Chat Completions API로 자연어 검색어를 해석한다 (MVP-L10, ADR 0036). 주소와 키는 ETF 임베딩과 같은 설정
 * ({@code GMS_BASE_URL}, {@code GMS_API_KEY})을 쓴다. 정해진 JSON 스키마(strict)와 temperature 0으로 부르고, 허용값 밖 값은
 * {@link SearchInterpretationParser}가 버린다. 검색어 원문만 보내고 회원 ID 등 식별자는 보내지 않는다.
 */
@Component
public class GmsSearchInterpreter implements SearchInterpreter {

	private static final Duration CONNECT_TIMEOUT = Duration.ofSeconds(5);
	/** 목록 화면이 기다리는 시간이라 임베딩 배치(30초)보다 짧게 둔다 */
	private static final Duration READ_TIMEOUT = Duration.ofSeconds(10);
	private static final JsonMapper JSON = JsonMapper.builder().build();

	// @formatter:off (프롬프트를 한 줄씩 둔다)
	private static final String PROMPT = String.join("\n",
		"너는 한국 ETF 검색어를 정해진 JSON으로만 바꾸는 해석기다. 검색어에 없는 조건을 지어내지 않는다.",
		"- searchIntent: ETF를 찾는 검색이면 ETF_SEARCH다. '반도체 ETF가 뭐야?', '배당 많이 주는 거 추천해줘', '미국 채권 있어?'처럼",
		"  조건에 맞는 ETF를 묻는 질문도 ETF_SEARCH다. ETF라는 개념 자체를 묻거나('ETF가 뭐야?') 매수·매도 판단이나 시점을 묻는 말",
		"  ('오늘 사도 돼?')처럼 ETF를 찾는 뜻이 아니면 OTHER다.",
		"- assetClass: 자산 유형. 주식 STOCK, 채권 BOND, 원자재 COMMODITY, 부동산 REAL_ESTATE, 통화 CURRENCY, 혼합 MIXED, 기타 OTHER.",
		"- region: 투자 지역. 국내 DOMESTIC, 미국 US, 그 밖의 해외 OTHER_OVERSEAS.",
		"- theme: 반도체, AI·기술, 2차전지 중 하나.",
		"- riskLevel: '안전한', '위험 적은'처럼 위험을 말하면 1~6. 6이 가장 안전하고 1이 가장 위험하다. 이 값 이상으로 안전한 ETF를 찾는다.",
		"- yieldMultiple: 레버리지면 LEVERAGE, 인버스면 INVERSE. 말하지 않으면 null.",
		"- currencyHedged: 환헤지면 true, 환노출이면 false.",
		"- issuer: 운용사. 주어진 목록의 이름 중 하나만 쓴다(예: 삼성 → 삼성자산운용).",
		"- lowTotalFee: '수수료 싼', '보수 낮은'이면 true.",
		"- highDistributionRate: '배당 많이', '분배금 많은'이면 true.",
		"- 기간 수익률('많이 오른')은 조건으로 쓰지 않는다.",
		"- remainingText: 검색어에서 위 조건으로 바꾼 말과 'ETF', '찾아줘', '뭐야' 같은 군말을 뺀 나머지. 없으면 빈 문자열.",
		"  예: '엔비디아 많이 담은 ETF' → '엔비디아 많이 담은', '배당 많이 주는 반도체' → ''.",
		"- 해당하지 않는 조건은 null(불리언 정렬 조건은 false)로 둔다.");
	// @formatter:on

	private final String model;
	private final String apiKey;
	private final String completionsUri;
	private final String addressProblem;
	private final RestClient restClient;

	@Autowired
	public GmsSearchInterpreter(EtfEmbeddingProperties gms, EtfSearchProperties search) {
		this(gms, search, READ_TIMEOUT);
	}

	GmsSearchInterpreter(EtfEmbeddingProperties gms, EtfSearchProperties search, Duration readTimeout) {
		this.model = search.llmModel();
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
	public SearchInterpretation interpret(String text, List<String> issuers) {
		if (addressProblem != null) {
			throw new SearchInterpretationFailedException(addressProblem);
		}
		if (isBlank(apiKey)) {
			throw new SearchInterpretationFailedException("GMS_API_KEY 미설정");
		}
		Result result;
		try {
			result = restClient.post()
				.uri(completionsUri)
				.header(HttpHeaders.AUTHORIZATION, "Bearer " + apiKey)
				.contentType(MediaType.APPLICATION_JSON)
				.body(body(text, issuers))
				.retrieve()
				.body(Result.class);
		} catch (RestClientResponseException ex) {
			// 응답 본문, 요청 헤더(API 키), 요청 주소, 검색어는 남기지 않는다
			throw new SearchInterpretationFailedException(
				"검색어 해석 API 오류 응답 status=" + ex.getStatusCode().value(), ex);
		} catch (RestClientException ex) {
			throw new SearchInterpretationFailedException(
				"검색어 해석 API 호출 실패 cause=" + ex.getClass().getSimpleName(), ex);
		}
		Choice choice = result == null || result.choices() == null || result.choices().isEmpty() ? null
			: result.choices().getFirst();
		String content = choice == null || choice.message() == null ? null : choice.message().content();
		if (content == null || content.isBlank()) {
			throw new SearchInterpretationFailedException("검색어 해석 API 응답에 내용이 없다");
		}
		Map<String, Object> raw;
		try {
			// @formatter:off (빈 익명 클래스 본문을 Checkstyle 규칙대로 둔다)
			raw = JSON.readValue(content, new TypeReference<Map<String, Object>>() {
			});
			// @formatter:on
		} catch (JacksonException ex) {
			throw new SearchInterpretationFailedException("검색어 해석 API 응답을 JSON으로 읽지 못했다");
		}
		if (raw == null) {
			throw new SearchInterpretationFailedException("검색어 해석 API 응답이 JSON 객체가 아니다");
		}
		return SearchInterpretationParser.parse(raw, Set.copyOf(issuers));
	}

	private Map<String, Object> body(String text, List<String> issuers) {
		Map<String, Object> body = new LinkedHashMap<>();
		body.put("model", model);
		body.put("temperature", 0);
		body.put("messages", List.of(Map.of("role", "system", "content", PROMPT + "\n운용사 목록: "
			+ String.join(", ", issuers)), Map.of("role", "user", "content", text)));
		body.put("response_format", Map.of("type", "json_schema", "json_schema",
			Map.of("name", "etf_search_interpretation", "strict", true, "schema", schema(issuers))));
		return body;
	}

	private static Map<String, Object> schema(List<String> issuers) {
		Map<String, Object> properties = new LinkedHashMap<>();
		properties.put("searchIntent", Map.of("type", "string", "enum", List.of("ETF_SEARCH", "OTHER")));
		properties.put("assetClass", nullableEnum(SearchInterpretationParser.ASSET_CLASSES));
		properties.put("region", nullableEnum(SearchInterpretationParser.REGIONS));
		properties.put("theme", nullableEnum(SearchInterpretationParser.THEMES));
		properties.put("riskLevel", Map.of("type", List.of("integer", "null"), "minimum",
			SearchInterpretationParser.MIN_RISK_LEVEL, "maximum", SearchInterpretationParser.MAX_RISK_LEVEL));
		properties.put("yieldMultiple", nullableEnum(SearchInterpretationParser.YIELD_MULTIPLES));
		properties.put("currencyHedged", Map.of("type", List.of("boolean", "null")));
		properties.put("issuer", nullableEnum(issuers));
		properties.put("lowTotalFee", Map.of("type", "boolean"));
		properties.put("highDistributionRate", Map.of("type", "boolean"));
		properties.put("remainingText", Map.of("type", "string"));
		return Map.of("type", "object", "properties", properties, "required", List.copyOf(properties.keySet()),
			"additionalProperties", false);
	}

	private static Map<String, Object> nullableEnum(Collection<String> values) {
		List<Object> allowed = new ArrayList<>(values.stream().sorted().toList());
		allowed.add(null);
		Map<String, Object> property = new LinkedHashMap<>();
		property.put("type", List.of("string", "null"));
		property.put("enum", allowed);
		return property;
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
