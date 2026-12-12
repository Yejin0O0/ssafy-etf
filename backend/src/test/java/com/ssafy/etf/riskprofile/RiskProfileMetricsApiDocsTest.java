package com.ssafy.etf.riskprofile;

import static org.assertj.core.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.LinkedHashSet;
import java.util.Set;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import com.ssafy.etf.support.MockAllMappers;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** 지표 조회 응답의 스키마 이름은 BE 컨벤션(응답 DTO는 Response로 끝낸다)을 따른다. FE 타입 이름이 여기서 생성된다. DB 없이 돈다. */
@SpringBootTest(properties = {
	"spring.autoconfigure.exclude=org.springframework.boot.jdbc.autoconfigure.DataSourceAutoConfiguration",
	"spring.flyway.enabled=false"})
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(MockAllMappers.class)
class RiskProfileMetricsApiDocsTest {

	private static final String SCHEMA_PREFIX = "#/components/schemas/";

	@Autowired
	private MockMvc mvc;

	@Test
	@DisplayName("지표 조회 응답과 그 안의 스키마는 도메인 이름으로 시작하고 Response로 끝난다")
	void responseSchemaNames() throws Exception {
		String body = mvc.perform(get("/v3/api-docs")).andReturn().getResponse().getContentAsString();
		JsonNode docs = JsonMapper.builder().build().readTree(body);
		JsonNode content = docs.at("/paths/~1api~1v1~1admin~1risk-profile-metrics/get/responses/200/content");
		assertThat(content.isMissingNode()).as("지표 조회 200 응답이 명세에 있어야 한다").isFalse();

		Set<String> names = new LinkedHashSet<>();
		Deque<JsonNode> pending = new ArrayDeque<>();
		pending.push(content);
		while (!pending.isEmpty()) {
			JsonNode node = pending.pop();
			String ref = node.path("$ref").asText("");
			if (ref.startsWith(SCHEMA_PREFIX)) {
				String name = ref.substring(SCHEMA_PREFIX.length());
				if (names.add(name)) {
					pending.push(docs.at("/components/schemas/" + name));
				}
			}
			node.forEach(pending::push);
		}

		assertThat(names).containsExactlyInAnyOrder("RiskProfileMetricsResponse", "RiskProfileCompletionResponse",
			"RiskProfileShareConversionResponse", "RiskProfileConversionResponse");
	}
}
