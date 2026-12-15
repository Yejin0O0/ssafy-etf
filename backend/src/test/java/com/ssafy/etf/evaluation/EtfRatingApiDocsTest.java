package com.ssafy.etf.evaluation;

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

/** 평가 값이 명세에 값 목록으로 나와 FE 타입이 유니언이 된다 (MVP-D08·D09, Issue #238). DB 없이 돈다. */
@SpringBootTest(properties = {
	"spring.autoconfigure.exclude=org.springframework.boot.jdbc.autoconfigure.DataSourceAutoConfiguration",
	"spring.flyway.enabled=false"})
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(MockAllMappers.class)
class EtfRatingApiDocsTest {

	private static final String PATH = "/paths/~1api~1v1~1etfs~1{ticker}~1rating";

	@Autowired
	private MockMvc mvc;

	@Test
	@DisplayName("요청의 rating은 LIKE·DISLIKE·NONE, 응답의 내 평가는 LIKE·DISLIKE만 받고 응답 필드는 모두 필수다")
	void ratingValues() throws Exception {
		JsonNode docs = docs();
		assertThat(values(docs.at("/components/schemas/EtfRatingRequest/properties/rating")))
			.containsExactly("LIKE", "DISLIKE", "NONE");
		assertThat(values(docs.at("/components/schemas/EtfRatingResponse/properties/myRating")))
			.containsExactly("LIKE", "DISLIKE");
		assertThat(values(docs.at("/components/schemas/EtfRatingResponse/required")))
			.containsExactlyInAnyOrder("totalCount", "likeCount", "demoIncluded", "myRating");
		assertThat(values(docs.at("/components/schemas/EtfRatingRequest/required"))).containsExactly("rating");
	}

	@Test
	@DisplayName("조회와 평가 남기기는 같은 경로에 있고 응답 본문이 같으며, 남기기만 인증 필수로 표시된다")
	void getAndPutShareResponse() throws Exception {
		JsonNode path = docs().at(PATH);

		assertThat(path.at("/get/operationId").asText()).isEqualTo("getEtfRating");
		assertThat(path.at("/put/operationId").asText()).isEqualTo("putEtfRating");
		assertThat(path.at("/get/responses/200/content/*~1*/schema/$ref").asText())
			.isEqualTo(path.at("/put/responses/200/content/*~1*/schema/$ref").asText())
			.endsWith("EtfRatingResponse");
		assertThat(path.at("/put/security").isEmpty()).isFalse();
		assertThat(path.at("/get/security").isMissingNode() || path.at("/get/security").isEmpty()).isTrue();
		assertThat(path.at("/put/responses/409/description").asText()).contains("ETF_DELISTED");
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
