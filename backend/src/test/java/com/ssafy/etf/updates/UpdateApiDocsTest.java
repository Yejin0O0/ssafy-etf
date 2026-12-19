package com.ssafy.etf.updates;

import static org.assertj.core.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;

import java.util.ArrayList;
import java.util.List;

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

/** ETF 소식 응답 모양이 명세에 있고 FE 타입이 유니언이 된다 (UPD-01~05, Issue #349). DB 없이 돈다. */
@SpringBootTest(properties = {
	"spring.autoconfigure.exclude=org.springframework.boot.jdbc.autoconfigure.DataSourceAutoConfiguration",
	"spring.flyway.enabled=false"})
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(MockAllMappers.class)
class UpdateApiDocsTest {

	@Autowired
	private MockMvc mvc;

	@Test
	@DisplayName("전체 소식 조회에는 page 같은 쿼리 파라미터가 없고 인증 선택이다")
	void noPageParameter() throws Exception {
		JsonNode get = docs().at("/paths/~1api~1v1~1updates/get");

		assertThat(get.at("/operationId").asText()).isEqualTo("getUpdates");
		assertThat(get.at("/parameters").isMissingNode() || get.at("/parameters").isEmpty()).isTrue();
		assertThat(get.at("/security").isMissingNode() || get.at("/security").isEmpty()).isTrue();
		assertThat(get.at("/responses/200/content/*~1*/schema/$ref").asText()).endsWith("UpdatesResponse");
	}

	@Test
	@DisplayName("상세는 소식 ID 경로이고 404 UPDATE_NOT_FOUND를 적는다")
	void detail() throws Exception {
		JsonNode get = docs().at("/paths/~1api~1v1~1updates~1{updateId}/get");

		assertThat(get.at("/operationId").asText()).isEqualTo("getUpdate");
		assertThat(get.at("/responses/404/description").asText()).contains("UPDATE_NOT_FOUND");
		assertThat(get.at("/responses/200/content/*~1*/schema/$ref").asText()).endsWith("UpdateDetailResponse");
	}

	@Test
	@DisplayName("종류 값은 값 목록으로 나오고 응답 필드는 모두 필수(null 허용은 nullable)다")
	void enumsAndRequired() throws Exception {
		JsonNode schemas = docs().at("/components/schemas");

		assertThat(values(schemas.at("/UpdateHeadlineResponse/properties/type"))).containsExactly("UPDATE",
			"CONCEPT");
		assertThat(values(schemas.at("/UpdateHeadlineResponse/properties/conceptKey"))).containsExactly(
			"DISTRIBUTION", "TOTAL_FEE", "INDEX", "CURRENCY_HEDGE", "DELISTING_MONEY");
		assertThat(values(schemas.at("/UpdateMarketRowResponse/properties/type"))).containsExactly("UPDATE",
			"WEEK_GROUP");
		assertThat(values(schemas.at("/RelatedEtfInfoResponse/properties/type"))).containsExactly(
			"INTEREST_HOLDING", "HOLDING_ETF_COUNT", "ETF");
		assertThat(values(schemas.at("/UpdateNextActionResponse/properties/type"))).containsExactly("ETF_HOLDINGS",
			"ETF_DETAIL", "DELISTING_GUIDE", "BASE_RATE_CONCEPT");
		assertThat(values(schemas.at("/UpdatesResponse/required"))).containsExactlyInAnyOrder("asOf", "headline",
			"interest", "market");
		assertThat(values(schemas.at("/UpdateDetailResponse/required"))).contains("correctedBy", "fallback",
			"expired", "explanation", "relatedEtfInfo", "nextAction");
	}

	private JsonNode docs() throws Exception {
		String body = mvc.perform(get("/v3/api-docs")).andReturn().getResponse().getContentAsString();
		return JsonMapper.builder().build().readTree(body);
	}

	private static List<String> values(JsonNode node) {
		JsonNode array = node.has("enum") ? node.get("enum") : node;
		List<String> result = new ArrayList<>();
		array.forEach(item -> {
			if (!item.isNull()) {
				result.add(item.asText());
			}
		});
		return result;
	}
}
