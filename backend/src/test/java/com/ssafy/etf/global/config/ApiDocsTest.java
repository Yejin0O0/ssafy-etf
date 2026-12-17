package com.ssafy.etf.global.config;

import static org.assertj.core.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import com.ssafy.etf.support.TestDatabaseCondition;
import com.ssafy.etf.support.TestDatabaseConfig;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * 실제 API 명세(/v3/api-docs)의 오류 응답이 서버가 돌려주는 Problem Details와 같다 (API 규약 6·8절, Issue #43).
 * FE 타입({@code schema.d.ts})이 이 명세에서 생성되므로, 오류 응답에 정상 반환형이 붙으면 FE 계약이 실제와 달라진다.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(TestDatabaseConfig.class)
@ExtendWith(TestDatabaseCondition.class)
class ApiDocsTest {

	private static final String PROBLEM_JSON = "application/problem+json";
	private static final String PROBLEM_REF = "#/components/schemas/ProblemResponse";

	@Autowired
	private MockMvc mockMvc;

	private JsonNode apiDocs;

	@BeforeEach
	void loadApiDocs() throws Exception {
		String body = mockMvc.perform(get("/v3/api-docs")).andReturn().getResponse().getContentAsString();
		apiDocs = JsonMapper.builder().build().readTree(body);
	}

	@Test
	@DisplayName("모든 API의 4xx·5xx 응답은 application/problem+json 하나와 ProblemResponse 스키마다")
	void describesEveryErrorResponseAsProblemDetails() {
		List<String> errorResponses = new ArrayList<>();
		List<String> wrong = new ArrayList<>();
		forEachResponse((operation, status, response) -> {
			if (!isError(status)) {
				return;
			}
			errorResponses.add(operation + " " + status);
			JsonNode content = response.path("content");
			boolean onlyProblem = content.size() == 1
				&& PROBLEM_REF.equals(content.path(PROBLEM_JSON).path("schema").path("$ref").asText());
			if (!onlyProblem) {
				wrong.add(operation + " " + status + " -> " + content);
			}
		});

		assertThat(errorResponses).as("오류 응답이 하나도 없으면 검사가 의미 없다").isNotEmpty();
		assertThat(wrong).isEmpty();
	}

	@Test
	@DisplayName("2xx 응답에는 ProblemResponse를 붙이지 않는다")
	void keepsSuccessResponses() {
		List<String> wrong = new ArrayList<>();
		forEachResponse((operation, status, response) -> {
			if (!isError(status) && response.toString().contains(PROBLEM_REF)) {
				wrong.add(operation + " " + status);
			}
		});

		assertThat(wrong).isEmpty();
		assertThat(apiDocs.at("/paths/~1api~1v1~1members~1me/get/responses/200/content/*~1*/schema/$ref").asText())
			.isEqualTo("#/components/schemas/MyInfoResponse");
	}

	@Test
	@DisplayName("ProblemResponse와 FieldErrorResponse의 항상 있는 필드는 필수로 명세한다")
	void marksAlwaysPresentFieldsRequired() {
		JsonNode schemas = apiDocs.path("components").path("schemas");

		assertThat(texts(schemas.path("ProblemResponse").path("required")))
			.containsExactlyInAnyOrder("type", "title", "status", "code", "errors");
		assertThat(texts(schemas.path("FieldErrorResponse").path("required")))
			.containsExactlyInAnyOrder("field", "code", "reason");
	}

	@Test
	@DisplayName("서버가 오류 응답에 더하는 확장 필드(remainingAttempts, retryAfterSeconds)를 선택 필드로 명세한다")
	void describesExtensionFields() {
		JsonNode problem = apiDocs.path("components").path("schemas").path("ProblemResponse");

		assertThat(problem.path("properties").has("remainingAttempts")).isTrue();
		assertThat(problem.path("properties").has("retryAfterSeconds")).isTrue();
		assertThat(texts(problem.path("required"))).doesNotContain("remainingAttempts", "retryAfterSeconds");
	}

	@Test
	@DisplayName("null일 수 있는 객체 필드는 $ref와 null의 oneOf로 명세한다. FE 생성 타입이 null을 포함하게 한다")
	void describesNullableObjectFieldsAsOneOf() {
		JsonNode schemas = apiDocs.path("components").path("schemas");
		for (String path : List.of("/EtfListResponse/properties/searchInterpretation",
			"/BatchStatusResponse/properties/running")) {
			JsonNode field = schemas.at(path);
			assertThat(field.has("$ref")).as(path).isFalse();
			assertThat(field.path("oneOf").toString()).as(path).contains("#/components/schemas/").contains("\"null\"");
		}
	}

	@Test
	@DisplayName("홈 캐러셀 API를 listHomeEtfIndex로 명세하고, 대표가 없는 자리의 ETF 필드는 nullable이다")
	void describesHomeEtfIndex() {
		JsonNode operation = apiDocs.at("/paths/~1api~1v1~1home~1etf-index/get");
		JsonNode item = apiDocs.at("/components/schemas/HomeEtfIndexItem");

		assertThat(operation.path("operationId").asText()).isEqualTo("listHomeEtfIndex");
		assertThat(texts(apiDocs.at("/components/schemas/HomeEtfIndexResponse/required")))
			.containsExactlyInAnyOrder("baseDate", "items");
		assertThat(texts(item.path("required")))
			.containsExactlyInAnyOrder("homeIndex", "ticker", "name", "assetClass", "region", "missingReasons");
		assertThat(item.at("/properties/ticker/description").asText()).contains("대표 없음");
		assertThat(item.at("/properties/region/description").asText()).contains("ticker");
		for (String field : List.of("ticker", "name", "assetClass", "region")) {
			assertThat(item.at("/properties/" + field + "/nullable").asBoolean(false)
				|| item.at("/properties/" + field + "/type").toString().contains("null")).as(field).isTrue();
		}
	}

	private void forEachResponse(ResponseVisitor visitor) {
		for (Map.Entry<String, JsonNode> path : apiDocs.path("paths").properties()) {
			for (Map.Entry<String, JsonNode> method : path.getValue().properties()) {
				String operation = method.getKey().toUpperCase() + " " + path.getKey();
				for (Map.Entry<String, JsonNode> response : method.getValue().path("responses").properties()) {
					visitor.visit(operation, response.getKey(), response.getValue());
				}
			}
		}
	}

	private static boolean isError(String status) {
		return status.startsWith("4") || status.startsWith("5");
	}

	private static List<String> texts(JsonNode array) {
		List<String> values = new ArrayList<>();
		array.forEach(node -> values.add(node.asText()));
		return values;
	}

	@FunctionalInterface
	private interface ResponseVisitor {
		void visit(String operation, String status, JsonNode response);
	}
}
